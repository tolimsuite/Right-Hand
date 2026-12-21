package cn.tolim.righthand.application.core.diagnostics;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.platform.domain.RightHandDiagnosticDelivery;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class DiagnosticService {
    private final DiagnosticSettings settings;
    private final DiagnosticSecretStore secrets;
    private final DiagnosticMetadata metadata;
    private final DiagnosticRepository mapper;
    private final DiagnosticHandlingStatus handling;
    private final DiagnosticCapture capture;
    private final TransactionTemplate transactions;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread t = new Thread(task, "diagnostic-scheduler");
        t.setDaemon(true);
        return t;
    });
    private final ThreadPoolExecutor sender = new ThreadPoolExecutor(
            2,
            2,
            30,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16),
            task -> {
                Thread t = new Thread(task, "diagnostic-sender");
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.AbortPolicy());
    private final AtomicBoolean polling = new AtomicBoolean();
    private long lastCleanup;

    @PostConstruct
    void start() {
        scheduler.scheduleWithFixedDelay(this::dispatch, 5, 5, TimeUnit.SECONDS);
    }

    @PreDestroy
    void stop() {
        scheduler.shutdownNow();
        sender.shutdownNow();
    }

    public JSONObject view() {
        JSONObject view = settings.publicView();
        view.put("captureFailures", capture.captureFailures.get());
        try {
            JSONObject config = metadata.get();
            view.put("metadata", config);
        } catch (Exception unavailable) {
            view.put("metadataError", unavailable.getMessage());
        }
        return view;
    }

    public JSONObject save(JSONObject request) {
        if (request == null || !request.containsKey("enabled") || !(request.get("enabled") instanceof Boolean))
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.1"));
        if (request.size() == 1) return settings.updateEnabled(request.getBooleanValue("enabled"));
        if (request.size() != 2 || !request.containsKey("aesKey"))
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.2"));
        requireApproved();
        return settings.update(request.getBooleanValue("enabled"), request.getString("aesKey"));
    }

    public JSONObject generateKey() {
        requireApproved();
        requireEnabled();
        String key = DiagnosticCrypto.generateKey();
        settings.update(true, key);
        JSONObject value = new JSONObject();
        value.put("aesKey", key);
        return value;
    }

    public Map<String, Object> page(int page, int size) {
        requireApproved();
        requireEnabled();
        int safeSize = Math.min(100, Math.max(1, size));
        List<Map<String, Object>> rows = mapper.page((Math.max(1, page) - 1) * safeSize, safeSize);
        handling.attach(rows);
        return Map.of("rows", rows, "total", mapper.count());
    }

    public Map<String, Object> detail(String eventId) {
        requireApproved();
        requireEnabled();
        Map<String, Object> event = mapper.detail(eventId);
        if (event == null)
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.3"));
        event.put("diagnostic", JSON.parse(String.valueOf(event.remove("diagnosticJson"))));
        return event;
    }

    public synchronized JSONObject apply(JSONObject input) {
        JSONObject currentAccess = access(true);
        if ("unavailable".equals(currentAccess.getString("status")))
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.4"), 403);
        if (currentAccess.getBooleanValue("canOperate") || "pending".equals(currentAccess.getString("status")))
            return currentAccess;
        if (!currentAccess.getBooleanValue("canApply"))
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.5"), 403);
        if (input == null)
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.6"));
        JSONObject request = new JSONObject();
        request.put("instanceId", settings.instanceId());
        request.put("applicationId", UUID.randomUUID().toString());
        request.put("platformName", required(input, "platformName", 100));
        request.put("contact", required(input, "contact", 250));
        request.put("description", required(input, "description", 2000));
        JSONObject result = remote("POST", metadata.get().getString("whitelistApplicationUrl"), request, null);
        String queryToken = result.getString("queryToken");
        result.remove("queryToken");
        if (queryToken == null || queryToken.isBlank())
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.7"));
        settings.mutate(current -> {
            archiveApplication(current);
            current.put("applicationQueryToken", queryToken);
            current.put("application", result);
        });
        return mergeAccess(currentAccess, result, true);
    }

    public synchronized JSONObject refreshApplication() {
        return access(true);
    }

    public synchronized JSONObject access() {
        return access(false);
    }

    public synchronized JSONObject access(boolean force) {
        JSONObject config;
        try {
            config = metadata.get(force);
        } catch (Exception unavailable) {
            return unavailable("官方诊断配置暂不可用");
        }
        JSONObject actual;
        try {
            actual = remote(
                    "GET", config.getString("accessStatusUrl") + "?instanceId=" + settings.instanceId(), null, null);
        } catch (Exception unavailable) {
            return unavailable("暂时无法查询授权状态");
        }
        String observed = actual.getString("observedIp");
        if (observed == null || observed.isBlank()) return unavailable("未取得服务器出口 IP");
        JSONObject state = settings.read();
        JSONObject application = state.getJSONObject("application");
        String invalidApplicationReason = null;
        if (application != null && !observed.equals(application.getString("observedIp"))) {
            settings.mutate(current -> {
                archiveApplication(current);
                clearApplication(current);
            });
            application = null;
            invalidApplicationReason = "服务器出口 IP 已变化，请重新申请";
        }
        if (application != null) {
            String id = application.getString("applicationId");
            String token = state.getString("applicationQueryToken");
            try {
                if (id == null || token == null) throw new RemoteFailure(403);
                application = remote(
                        "GET",
                        config.getString("whitelistApplicationUrl") + "/" + DiagnosticCapture.validId(id),
                        null,
                        token);
                application.remove("queryToken");
                JSONObject verifiedApplication = application;
                settings.mutate(current -> current.put("application", verifiedApplication));
            } catch (RemoteFailure missing) {
                if (missing.status != 403 && missing.status != 404) return unavailable("暂时无法查询申请状态");
                settings.mutate(current -> {
                    archiveApplication(current);
                    clearApplication(current);
                });
                application = null;
                invalidApplicationReason = "原申请在当前授权服务不可用，请重新申请";
            } catch (Exception unavailable) {
                return unavailable("暂时无法查询申请状态");
            }
        }
        boolean approved = "approved".equals(actual.getString("status")) && actual.getBooleanValue("authorized");
        settings.mutate(current -> {
            current.put("accessStatus", approved ? "approved" : "none");
            current.put("accessCheckedAt", System.currentTimeMillis());
            current.put("accessObservedIp", observed);
        });
        JSONObject result =
                mergeAccess(actual, application, settings.read().getString("applicationQueryToken") != null);
        if (!approved && invalidApplicationReason != null) result.put("reason", invalidApplicationReason);
        return result;
    }

    private JSONObject mergeAccess(JSONObject actual, JSONObject application, boolean tokenSaved) {
        boolean approved = "approved".equals(actual.getString("status"))
                && actual.getBooleanValue("authorized")
                && actual.getString("observedIp") != null
                && !actual.getString("observedIp").isBlank();
        JSONObject result = new JSONObject();
        result.put("observedIp", actual.getString("observedIp"));
        result.put("authorized", approved);
        result.put("canOperate", approved);
        result.put("queryCredentialSaved", application != null && tokenSaved);
        if (application != null) {
            result.put("applicationId", application.getString("applicationId"));
            result.put("reason", application.getString("reason"));
        }
        String status = approved ? "approved" : application == null ? "none" : application.getString("status");
        if (!approved && "approved".equals(status)) {
            status = "revoked";
            result.put("reason", "当前服务器出口 IP 已无有效授权，请重新申请");
        }
        result.put("status", status);
        result.put("canApply", !approved && !"pending".equals(status));
        return result;
    }

    private JSONObject unavailable(String reason) {
        JSONObject result = new JSONObject();
        result.put("status", "unavailable");
        result.put("authorized", false);
        result.put("canOperate", false);
        result.put("canApply", false);
        result.put("queryCredentialSaved", settings.read().getString("applicationQueryToken") != null);
        result.put("reason", reason);
        JSONObject application = settings.read().getJSONObject("application");
        if (application != null) result.put("applicationId", application.getString("applicationId"));
        return result;
    }

    private void archiveApplication(JSONObject state) {
        JSONObject application = state.getJSONObject("application");
        if (application == null) return;
        com.alibaba.fastjson2.JSONArray history = state.getJSONArray("applicationHistory");
        if (history == null) history = new com.alibaba.fastjson2.JSONArray();
        history.add(application);
        while (history.size() > 20) history.remove(0);
        state.put("applicationHistory", history);
    }

    private void clearApplication(JSONObject state) {
        for (String field : List.of(
                "application",
                "applicationQueryToken",
                "verificationId",
                "verificationQueryToken",
                "verificationStartedAt",
                "supportVerificationToken",
                "supportServer")) state.remove(field);
    }

    private void requireApproved() {
        JSONObject access = access();
        if (!access.getBooleanValue("canOperate"))
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.8"), 403);
    }

    public synchronized JSONObject verify(JSONObject request) {
        requireApproved();
        requireEnabled();
        if (!request.getBooleanValue("consent"))
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.9"));
        JSONObject server = request.getJSONObject("server");
        if (server == null)
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.10"));
        JSONObject verifiedServer = new JSONObject();
        verifiedServer.put("host", required(server, "host", 253));
        verifiedServer.put("username", required(server, "username", 100));
        verifiedServer.put("password", required(server, "password", 1024));
        int port = server.getIntValue("port");
        if (port < 1 || port > 65535)
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.11"));
        verifiedServer.put("port", port);
        JSONObject payload = new JSONObject();
        payload.put("server", verifiedServer);
        payload.put("consent", true);
        JSONObject config = metadata.get();
        JSONObject result = remote(
                "POST",
                config.getString("supportVerificationUrl"),
                envelope(payload, UUID.randomUUID().toString(), config),
                null);
        String queryToken = result.getString("queryToken");
        settings.mutate(state -> {
            state.put("verificationQueryToken", queryToken);
            state.put("verificationId", result.getString("verificationId"));
            state.put("verificationStartedAt", System.currentTimeMillis());
            state.put("supportServer", verifiedServer);
            state.remove("supportVerificationToken");
        });
        result.remove("queryToken");
        return result;
    }

    public synchronized JSONObject verification() {
        requireApproved();
        requireEnabled();
        JSONObject state = settings.read();
        String id = state.getString("verificationId");
        if (id == null
                || System.currentTimeMillis() - state.getLongValue("verificationStartedAt")
                        > DiagnosticRetention.VERIFICATION_USE_MILLIS)
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.12"));
        JSONObject result = remote(
                "GET",
                metadata.get().getString("supportVerificationUrl") + "/" + DiagnosticCapture.validId(id),
                null,
                state.getString("verificationQueryToken"));
        if ("verified".equals(result.getString("status")))
            settings.mutate(current -> {
                if (id.equals(current.getString("verificationId")))
                    current.put("supportVerificationToken", result.getString("verificationToken"));
            });
        result.remove("queryToken");
        result.remove("verificationToken");
        return result;
    }

    public Map<String, Object> send(JSONObject input) {
        if (input == null)
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.13"));
        requireApproved();
        requireEnabled();
        JSONObject state = settings.read();
        Object selected = input.get("eventIds");
        if (!(selected instanceof List<?> eventIds)
                || eventIds.size() != 1
                || !(eventIds.get(0) instanceof String eventId)
                || !canonicalId(eventId))
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.14"));
        String selectedRequestId = null;
        if (input.containsKey("requestId")) {
            if (!(input.get("requestId") instanceof String requestId) || !canonicalId(requestId))
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.15"));
            selectedRequestId = requestId;
        }
        JSONObject options = new JSONObject();
        JSONObject optional = input.getJSONObject("optionalSupport");
        JSONObject support = optional == null ? new JSONObject() : optionalSupport(optional);
        if (input.getBooleanValue("includeServer")) {
            String verificationToken = state.getString("supportVerificationToken");
            if (verificationToken == null
                    || verificationToken.isBlank()
                    || System.currentTimeMillis() - state.getLongValue("verificationStartedAt")
                            > DiagnosticRetention.VERIFICATION_USE_MILLIS)
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.16"));
            JSONObject server = state.getJSONObject("supportServer");
            if (server == null)
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.17"));
            JSONObject attached = new JSONObject(server);
            attached.put("consent", true);
            attached.put("verified", true);
            support.put("server", attached);
            options.put("supportVerificationToken", verificationToken);
        }
        if (!support.isEmpty()) options.put("optionalSupport", support);
        options.put("expiresAt", System.currentTimeMillis() + DiagnosticRetention.LOCAL_MILLIS);
        List<String> reportIds = new ArrayList<>();
        String expectedRequestId = selectedRequestId;
        transactions.executeWithoutResult(transaction -> {
            mapper.lockAdmission();
            settings.ensureKey();
            Map<String, Object> event = mapper.reservationInfo(eventId);
            if (event == null)
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.18"));
            String actualRequestId = Objects.toString(event.get("requestId"), "");
            if (actualRequestId.isBlank() || expectedRequestId != null && !expectedRequestId.equals(actualRequestId))
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.19"));
            if (event.get("reportId") != null) {
                reportIds.add(String.valueOf(event.get("reportId")));
                return;
            }
            if (mapper.pending() >= 500)
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.20"));
            String reportId = UUID.randomUUID().toString();
            if (mapper.reserve(eventId, reportId) == 1) {
                mapper.enqueue(reportId, eventId, secrets.seal(options.toJSONString()));
                reportIds.add(reportId);
            } else throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.21"));
        });
        return Map.of("reportIds", reportIds, "message", "已提交发送，无需重复操作");
    }

    private Map<String, Object> envelope(JSONObject payload, String reportId, JSONObject config) {
        String aesKey = settings.read().getString("aesKey");
        if (aesKey == null || aesKey.isBlank())
            aesKey = transactions.execute(transaction -> {
                mapper.lockAdmission();
                return settings.ensureKey();
            });
        return DiagnosticCrypto.encrypt(
                payload.toJSONString(),
                aesKey,
                config.getString("rsaPublicKey"),
                config.getString("rsaKeyId"),
                reportId,
                settings.instanceId());
    }

    private void dispatch() {
        if (!polling.compareAndSet(false, true)) return;
        try {
            if (System.currentTimeMillis() - lastCleanup > 5000) {
                mapper.recover();
                transactions.executeWithoutResult(tx -> {
                    mapper.lockAdmission();
                    mapper.cleanupExpired();
                });
                lastCleanup = System.currentTimeMillis();
            }
            JSONObject state = settings.read();
            long startedAt = state.getLongValue("verificationStartedAt");
            if (startedAt > 0 && DiagnosticRetention.expired(startedAt, System.currentTimeMillis()))
                settings.mutate(current -> {
                    if (current.getLongValue("verificationStartedAt") == startedAt)
                        for (String field : List.of(
                                "verificationId",
                                "verificationQueryToken",
                                "verificationStartedAt",
                                "supportVerificationToken",
                                "supportServer")) current.remove(field);
                });
            if (!settings.enabled()) return;
            for (Map<String, Object> row : mapper.pendingRows()) {
                if (sender.getQueue().remainingCapacity() == 0) break;
                sender.execute(() -> {
                    if ("received".equals(row.get("status"))) checkReceipt(String.valueOf(row.get("reportId")));
                    else deliver(row);
                });
            }
        } catch (Exception ignored) {
        } finally {
            polling.set(false);
        }
    }

    private void deliver(Map<String, Object> row) {
        String id = String.valueOf(row.get("reportId"));
        if (mapper.claim(id) != 1) return;
        try {
            requireApproved();
            requireEnabled();
            RightHandDiagnosticDelivery delivery = mapper.delivery(id);
            if (delivery == null) return;
            if (DiagnosticRetention.expired(delivery.getCreateTime().getTime(), System.currentTimeMillis())
                    || mapper.detail(delivery.getEventId()) == null) {
                mapper.finish(id, "failed", "本地错误或报告已超过 7 天保留期");
                return;
            }
            String packet = delivery.getEnvelopeJson();
            JSONObject config = metadata.get();
            if (packet == null) {
                Map<String, Object> event = mapper.detail(String.valueOf(row.get("eventId")));
                if (event == null)
                    throw new ServiceException(
                            Messages.get("error.application_core.diagnostics.diagnostic_service.22"));
                JSONObject item = new JSONObject();
                item.put("eventId", event.get("eventId"));
                item.put("requestId", event.get("requestId"));
                item.put("requestTime", event.get("requestTime"));
                item.put("diagnostic", JSON.parse(String.valueOf(event.get("diagnosticJson"))));
                JSONObject payload = new JSONObject();
                payload.put("events", List.of(item));
                JSONObject options = delivery.getProtectedOptions() == null
                        ? new JSONObject()
                        : JSON.parseObject(secrets.open(delivery.getProtectedOptions()));
                if (System.currentTimeMillis() < options.getLongValue("expiresAt")) {
                    if (options.containsKey("optionalSupport"))
                        payload.put("optionalSupport", options.get("optionalSupport"));
                    if (options.containsKey("supportVerificationToken"))
                        payload.put("supportVerificationToken", options.get("supportVerificationToken"));
                }
                packet = JSON.toJSONString(envelope(payload, id, config));
                mapper.envelope(id, packet);
            }
            JSONObject receipt = remote("POST", config.getString("reportUrl"), JSON.parseObject(packet), null);
            if (receipt.getString("queryToken") == null)
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.23"));
            mapper.receipt(id, secrets.seal(receipt.getString("queryToken")));
        } catch (Exception error) {
            String message = error instanceof IllegalArgumentException ? error.getMessage() : "发送未完成，未自动重发";
            mapper.finish(id, error instanceof IllegalArgumentException ? "failed" : "unknown", message);
        }
    }

    public void retry(String id) {
        requireApproved();
        requireEnabled();
        RightHandDiagnosticDelivery delivery = mapper.delivery(id);
        if (delivery == null)
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.24"));
        if (DiagnosticRetention.expired(delivery.getCreateTime().getTime(), System.currentTimeMillis())
                || mapper.detail(delivery.getEventId()) == null)
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.25"));
        boolean queryOnly = delivery.getProtectedReceipt() != null;
        if (!queryOnly && delivery.getEnvelopeJson() != null) {
            long createdAt = JSON.parseObject(delivery.getEnvelopeJson()).getLongValue("createdAt");
            if (DiagnosticRetention.expired(createdAt, System.currentTimeMillis()))
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.26"));
        }
        transactions.executeWithoutResult(transaction -> {
            mapper.lockAdmission();
            if (mapper.pending() >= 500)
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.20"));
            if (mapper.retry(id, queryOnly) != 1)
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.27"));
        });
    }

    private void checkReceipt(String id) {
        if (mapper.claimReceipt(id) != 1) return;
        try {
            requireApproved();
            RightHandDiagnosticDelivery delivery = mapper.delivery(id);
            if (delivery == null) return;
            JSONObject packet = JSON.parseObject(delivery.getEnvelopeJson());
            JSONObject state = remote(
                    "GET",
                    metadata.get().getString("reportUrl") + "/" + id + "?instanceId=" + packet.getString("instanceId"),
                    null,
                    secrets.open(delivery.getProtectedReceipt()));
            String status = state.getString("status");
            if ("ready".equals(status)) mapper.finish(id, "delivered", "官方已完成接收和解密");
            else if ("failed".equals(status))
                mapper.finish(
                        id, "failed", "官方未能处理报告，可查看接收站错误编码：" + Objects.toString(state.getString("errorCode"), "未知"));
            else if (System.currentTimeMillis() - delivery.getCreateTime().getTime() > 60 * 60 * 1000L)
                mapper.finish(id, "unknown", "官方处理仍未确认，可手动重新查询");
            else mapper.finish(id, "received", "官方正在处理报告");
        } catch (Exception ignored) {
            mapper.finish(id, "unknown", "暂未取得官方终态，可手动重新查询");
        }
    }

    private JSONObject remote(String method, String url, Object body, String token) {
        HttpRequest request = "GET".equals(method) ? HttpRequest.get(url) : HttpRequest.post(url);
        request.timeout(15000).setFollowRedirects(false).header("Accept", "application/json");
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.body(JSON.toJSONString(body), "application/json");
        try (HttpResponse response = request.execute()) {
            if (response.getStatus() >= 300 && response.getStatus() < 400)
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.28"));
            String text = response.body();
            if (text == null || text.length() > 1024 * 1024)
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.29"));
            JSONObject result = JSON.parseObject(text);
            if (!response.isOk() || result.getIntValue("code") != 0) throw new RemoteFailure(response.getStatus());
            JSONObject data = result.getJSONObject("data");
            return data == null ? new JSONObject() : data;
        } catch (RemoteFailure known) {
            throw known;
        } catch (ServiceException known) {
            throw known;
        } catch (Exception unavailable) {
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.30"));
        }
    }

    private static final class RemoteFailure extends RuntimeException {
        private final int status;

        private RemoteFailure(int status) {
            this.status = status;
        }
    }

    private void requireEnabled() {
        if (!settings.enabled())
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.31"));
    }

    private JSONObject optionalSupport(JSONObject input) {
        JSONObject result = new JSONObject();
        for (String type : List.of("testAccount", "adminAccount")) {
            JSONObject account = input.getJSONObject(type);
            if (account != null) {
                JSONObject safe = new JSONObject();
                for (String field : List.of("username", "password")) {
                    String value = account.getString(field);
                    if (value != null && !value.isBlank()) {
                        if (value.length() > ("username".equals(field) ? 100 : 1024))
                            throw new ServiceException(
                                    Messages.get("error.application_core.diagnostics.diagnostic_service.32"));
                        safe.put(field, value);
                    }
                }
                if (!safe.isEmpty()) result.put(type, safe);
            }
        }
        String notes = input.getString("notes");
        if (notes != null && !notes.isBlank()) {
            if (notes.length() > 4000)
                throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.33"));
            result.put("notes", notes);
        }
        return result;
    }

    private String required(JSONObject input, String key, int max) {
        String value = input.getString(key);
        if (value == null || value.isBlank() || value.length() > max)
            throw new ServiceException(Messages.get("error.application_core.diagnostics.diagnostic_service.34"));
        return value.trim();
    }

    private boolean canonicalId(String value) {
        try {
            return UUID.fromString(value).toString().equals(value);
        } catch (Exception invalid) {
            return false;
        }
    }
}
