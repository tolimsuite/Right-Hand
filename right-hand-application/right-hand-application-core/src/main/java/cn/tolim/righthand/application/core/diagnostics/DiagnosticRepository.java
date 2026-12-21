package cn.tolim.righthand.application.core.diagnostics;

import cn.tolim.righthand.application.core.platform.domain.*;
import cn.tolim.righthand.application.core.platform.mapper.*;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DiagnosticRepository {
    private static final long RETENTION_MILLIS = DiagnosticRetention.LOCAL_MILLIS;
    private static final DateTimeFormatter REQUEST_TIME_FORMAT =
            new DateTimeFormatterBuilder().appendInstant(6).toFormatter();

    private static Date cutoff() {
        return new Date(System.currentTimeMillis() - RETENTION_MILLIS);
    }

    private final RightHandDiagnosticMapper events;
    private final RightHandDiagnosticDeliveryMapper deliveries;
    private final RightHandDiagnosticTraceMapper traces;
    private final RightHandConfigMapper configs;
    private volatile long capacityCheckedAt;
    private volatile long capacityBytes;

    public int insert(String id, String requestId, String time, String source, String json) {
        Long userId = null;
        try {
            userId = SecurityUtils.getUserId();
        } catch (Exception ignored) {
        }
        return insert(id, requestId, time, source, json, userId);
    }

    public int insert(String id, String requestId, String time, String source, String json, Long userId) {
        RightHandDiagnosticEvent row = new RightHandDiagnosticEvent();
        row.setEventId(id);
        row.setRequestId(requestId);
        row.setRequestTime(REQUEST_TIME_FORMAT.format(Instant.parse(time)));
        row.setSource(source);
        row.setDiagnosticJson(json);
        row.setCreateTime(new Date());
        row.setCreateBy("system");
        row.setUserId(userId);
        if ("server".equals(source) || "browser".equals(source))
            row.setCorrelationKey(
                    cn.hutool.crypto.SecureUtil.sha256(Objects.toString(userId, "anonymous") + ":" + requestId));
        try {
            int inserted = events.insert(row);
            capacityBytes += json.length() * 3L;
            return inserted;
        } catch (DuplicateKeyException duplicate) {
            if ("server".equals(source) && row.getCorrelationKey() != null) {
                RightHandDiagnosticEvent existing = events.selectOne(Wrappers.<RightHandDiagnosticEvent>lambdaQuery()
                        .eq(RightHandDiagnosticEvent::getCorrelationKey, row.getCorrelationKey()));
                if (existing != null && "browser".equals(existing.getSource())) {
                    JSONObject authoritative = JSON.parseObject(json);
                    JSONObject browser = JSON.parseObject(existing.getDiagnosticJson());
                    authoritative.put("browser", browser.get("browser"));
                    return events.update(
                            null,
                            Wrappers.<RightHandDiagnosticEvent>lambdaUpdate()
                                    .eq(RightHandDiagnosticEvent::getEventId, existing.getEventId())
                                    .eq(RightHandDiagnosticEvent::getSource, "browser")
                                    .set(RightHandDiagnosticEvent::getSource, "server")
                                    .set(RightHandDiagnosticEvent::getDiagnosticJson, authoritative.toJSONString()));
                }
            }
            if ("browser".equals(source) && row.getCorrelationKey() != null) {
                RightHandDiagnosticEvent existing = events.selectOne(Wrappers.<RightHandDiagnosticEvent>lambdaQuery()
                        .eq(RightHandDiagnosticEvent::getCorrelationKey, row.getCorrelationKey()));
                if (existing != null && "server".equals(existing.getSource())) {
                    JSONObject current = JSON.parseObject(existing.getDiagnosticJson());
                    if (!current.containsKey("browser")) {
                        current.put("browser", JSON.parseObject(json).get("browser"));
                        return events.update(
                                null,
                                Wrappers.<RightHandDiagnosticEvent>lambdaUpdate()
                                        .eq(RightHandDiagnosticEvent::getEventId, existing.getEventId())
                                        .eq(RightHandDiagnosticEvent::getDiagnosticJson, existing.getDiagnosticJson())
                                        .set(RightHandDiagnosticEvent::getDiagnosticJson, current.toJSONString()));
                    }
                }
            }
            return 0;
        }
    }

    public List<Map<String, Object>> page(int offset, int size) {
        List<Map<String, Object>> rows = events.selectMaps(Wrappers.<RightHandDiagnosticEvent>query()
                .select(
                        "event_id AS eventId",
                        "request_id AS requestId",
                        "request_time AS requestTime",
                        "source",
                        "report_id AS reportId",
                        "create_time AS createTime")
                .gt("create_time", cutoff())
                .orderByDesc("request_time", "create_time", "event_id")
                .last("LIMIT " + size + " OFFSET " + offset));
        List<String> ids = rows.stream()
                .map(row -> row.get("reportId"))
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .toList();
        if (!ids.isEmpty()) {
            List<RightHandDiagnosticDelivery> states =
                    deliveries.selectList(Wrappers.<RightHandDiagnosticDelivery>lambdaQuery()
                            .select(
                                    RightHandDiagnosticDelivery::getReportId,
                                    RightHandDiagnosticDelivery::getStatus,
                                    RightHandDiagnosticDelivery::getResultMessage)
                            .in(RightHandDiagnosticDelivery::getReportId, ids));
            for (Map<String, Object> row : rows)
                for (RightHandDiagnosticDelivery state : states)
                    if (state.getReportId().equals(row.get("reportId"))) {
                        row.put("deliveryStatus", state.getStatus());
                        row.put("deliveryMessage", state.getResultMessage());
                    }
        }
        return rows;
    }

    public long count() {
        return events.selectCount(
                Wrappers.<RightHandDiagnosticEvent>lambdaQuery().gt(RightHandDiagnosticEvent::getCreateTime, cutoff()));
    }

    public List<Map<String, Object>> statusCredentials(Collection<String> reportIds) {
        if (reportIds.isEmpty()) return List.of();
        return deliveries.selectMaps(Wrappers.<RightHandDiagnosticDelivery>query()
                .select(
                        "report_id AS reportId",
                        "CASE WHEN pg_input_is_valid(envelope_json,'jsonb') THEN envelope_json::jsonb ->> 'instanceId' END AS instanceId",
                        "protected_receipt AS protectedReceipt")
                .in("report_id", reportIds)
                .gt("create_time", cutoff()));
    }

    public Map<String, Object> reservationInfo(String id) {
        RightHandDiagnosticEvent row = events
                .selectList(Wrappers.<RightHandDiagnosticEvent>lambdaQuery()
                        .select(
                                RightHandDiagnosticEvent::getEventId,
                                RightHandDiagnosticEvent::getRequestId,
                                RightHandDiagnosticEvent::getReportId)
                        .eq(RightHandDiagnosticEvent::getEventId, id)
                        .gt(RightHandDiagnosticEvent::getCreateTime, cutoff())
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (row == null) return null;
        Map<String, Object> result = new HashMap<>();
        result.put("eventId", row.getEventId());
        result.put("requestId", row.getRequestId());
        result.put("reportId", row.getReportId());
        return result;
    }

    public Map<String, Object> detail(String id) {
        RightHandDiagnosticEvent row = events.selectOne(Wrappers.<RightHandDiagnosticEvent>lambdaQuery()
                .eq(RightHandDiagnosticEvent::getEventId, id)
                .gt(RightHandDiagnosticEvent::getCreateTime, cutoff()));
        if (row == null) return null;
        Map<String, Object> result = new HashMap<>();
        result.put("eventId", row.getEventId());
        result.put("requestId", row.getRequestId());
        result.put("requestTime", row.getRequestTime());
        result.put("source", row.getSource());
        result.put("reportId", row.getReportId());
        result.put("diagnosticJson", row.getDiagnosticJson());
        return result;
    }

    public int reserve(String eventId, String reportId) {
        return events.update(
                null,
                Wrappers.<RightHandDiagnosticEvent>lambdaUpdate()
                        .eq(RightHandDiagnosticEvent::getEventId, eventId)
                        .isNull(RightHandDiagnosticEvent::getReportId)
                        .set(RightHandDiagnosticEvent::getReportId, reportId));
    }

    public void enqueue(String reportId, String eventId, String options) {
        RightHandDiagnosticDelivery row = new RightHandDiagnosticDelivery();
        row.setReportId(reportId);
        row.setEventId(eventId);
        row.setProtectedOptions(options);
        row.setStatus("queued");
        row.setCreateTime(new Date());
        row.setUpdateTime(new Date());
        row.setCreateBy("system");
        row.setUpdateBy("system");
        deliveries.insert(row);
    }

    public void lockAdmission() {
        RightHandConfig lock = configs
                .selectList(Wrappers.<RightHandConfig>lambdaQuery()
                        .select(RightHandConfig::getId)
                        .eq(RightHandConfig::getCategory, DiagnosticSettings.CATEGORY)
                        .eq(RightHandConfig::getConfigName, "queue_lock")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (lock == null)
            throw new IllegalStateException(Messages.get("error.application_core.diagnostics.diagnostic_repository.1"));
    }

    public long pending() {
        return deliveries.selectCount(Wrappers.<RightHandDiagnosticDelivery>lambdaQuery()
                .gt(RightHandDiagnosticDelivery::getCreateTime, cutoff())
                .in(RightHandDiagnosticDelivery::getStatus, "queued", "sending", "received", "checking"));
    }

    public List<Map<String, Object>> pendingRows() {
        return deliveries.selectMaps(Wrappers.<RightHandDiagnosticDelivery>query()
                .select("report_id AS reportId", "event_id AS eventId", "status")
                .gt("create_time", cutoff())
                .and(query -> query.eq("status", "queued")
                        .or(nested -> nested.eq("status", "received")
                                .lt("update_time", new Date(System.currentTimeMillis() - 15000))))
                .orderByAsc("update_time")
                .last("LIMIT 2"));
    }

    public int claim(String id) {
        return deliveries.update(
                null,
                Wrappers.<RightHandDiagnosticDelivery>lambdaUpdate()
                        .eq(RightHandDiagnosticDelivery::getReportId, id)
                        .gt(RightHandDiagnosticDelivery::getCreateTime, cutoff())
                        .eq(RightHandDiagnosticDelivery::getStatus, "queued")
                        .set(RightHandDiagnosticDelivery::getStatus, "sending")
                        .set(RightHandDiagnosticDelivery::getUpdateTime, new Date())
                        .set(RightHandDiagnosticDelivery::getUpdateBy, "system"));
    }

    public int finish(String id, String status, String message) {
        return deliveries.update(
                null,
                Wrappers.<RightHandDiagnosticDelivery>lambdaUpdate()
                        .eq(RightHandDiagnosticDelivery::getReportId, id)
                        .in(RightHandDiagnosticDelivery::getStatus, "sending", "checking")
                        .set(RightHandDiagnosticDelivery::getStatus, status)
                        .set(RightHandDiagnosticDelivery::getResultMessage, message)
                        .set(RightHandDiagnosticDelivery::getUpdateTime, new Date())
                        .set(RightHandDiagnosticDelivery::getUpdateBy, "system"));
    }

    public RightHandDiagnosticDelivery delivery(String id) {
        return deliveries.selectById(id);
    }

    public void envelope(String id, String json) {
        deliveries.update(
                null,
                Wrappers.<RightHandDiagnosticDelivery>lambdaUpdate()
                        .eq(RightHandDiagnosticDelivery::getReportId, id)
                        .isNull(RightHandDiagnosticDelivery::getEnvelopeJson)
                        .set(RightHandDiagnosticDelivery::getEnvelopeJson, json)
                        .set(RightHandDiagnosticDelivery::getProtectedOptions, null)
                        .set(RightHandDiagnosticDelivery::getUpdateTime, new Date())
                        .set(RightHandDiagnosticDelivery::getUpdateBy, "system"));
    }

    public void receipt(String id, String receipt) {
        deliveries.update(
                null,
                Wrappers.<RightHandDiagnosticDelivery>lambdaUpdate()
                        .eq(RightHandDiagnosticDelivery::getReportId, id)
                        .eq(RightHandDiagnosticDelivery::getStatus, "sending")
                        .set(RightHandDiagnosticDelivery::getStatus, "received")
                        .set(RightHandDiagnosticDelivery::getProtectedReceipt, receipt)
                        .set(RightHandDiagnosticDelivery::getUpdateTime, new Date())
                        .set(RightHandDiagnosticDelivery::getUpdateBy, "system"));
    }

    public int claimReceipt(String id) {
        return deliveries.update(
                null,
                Wrappers.<RightHandDiagnosticDelivery>lambdaUpdate()
                        .eq(RightHandDiagnosticDelivery::getReportId, id)
                        .gt(RightHandDiagnosticDelivery::getCreateTime, cutoff())
                        .eq(RightHandDiagnosticDelivery::getStatus, "received")
                        .set(RightHandDiagnosticDelivery::getStatus, "checking")
                        .set(RightHandDiagnosticDelivery::getUpdateTime, new Date())
                        .set(RightHandDiagnosticDelivery::getUpdateBy, "system"));
    }

    public int retry(String id, boolean queryOnly) {
        return deliveries.update(
                null,
                Wrappers.<RightHandDiagnosticDelivery>lambdaUpdate()
                        .eq(RightHandDiagnosticDelivery::getReportId, id)
                        .gt(RightHandDiagnosticDelivery::getCreateTime, cutoff())
                        .in(RightHandDiagnosticDelivery::getStatus, "failed", "unknown")
                        .set(RightHandDiagnosticDelivery::getStatus, queryOnly ? "received" : "queued")
                        .set(RightHandDiagnosticDelivery::getResultMessage, null)
                        .set(RightHandDiagnosticDelivery::getUpdateTime, new Date())
                        .set(RightHandDiagnosticDelivery::getUpdateBy, "system"));
    }

    public void recover() {
        deliveries.update(
                null,
                Wrappers.<RightHandDiagnosticDelivery>lambdaUpdate()
                        .eq(RightHandDiagnosticDelivery::getStatus, "sending")
                        .lt(RightHandDiagnosticDelivery::getUpdateTime, new Date(System.currentTimeMillis() - 600000))
                        .set(RightHandDiagnosticDelivery::getStatus, "unknown")
                        .set(RightHandDiagnosticDelivery::getResultMessage, "发送进程中断，未自动重发")
                        .set(RightHandDiagnosticDelivery::getUpdateTime, new Date())
                        .set(RightHandDiagnosticDelivery::getUpdateBy, "system"));
        deliveries.update(
                null,
                Wrappers.<RightHandDiagnosticDelivery>lambdaUpdate()
                        .eq(RightHandDiagnosticDelivery::getStatus, "checking")
                        .lt(RightHandDiagnosticDelivery::getUpdateTime, new Date(System.currentTimeMillis() - 600000))
                        .set(RightHandDiagnosticDelivery::getStatus, "received")
                        .set(RightHandDiagnosticDelivery::getUpdateTime, new Date())
                        .set(RightHandDiagnosticDelivery::getUpdateBy, "system"));
    }

    public void cleanupExpired() {
        Date boundary = cutoff();
        deliveries.deleteExpiredOrOrphan(boundary);
        int removed = events.delete(
                Wrappers.<RightHandDiagnosticEvent>lambdaQuery().le(RightHandDiagnosticEvent::getCreateTime, boundary));
        traces.delete(
                Wrappers.<RightHandDiagnosticTrace>lambdaQuery().le(RightHandDiagnosticTrace::getCreateTime, boundary));
        if (removed > 0) capacityCheckedAt = 0;
    }

    public synchronized long storedBytes() {
        if (System.currentTimeMillis() - capacityCheckedAt > 60000) {
            List<Map<String, Object>> rows = events.selectMaps(Wrappers.<RightHandDiagnosticEvent>query()
                    .select("COALESCE(SUM(OCTET_LENGTH(diagnostic_json)),0) AS bytes"));
            capacityBytes = ((Number) rows.get(0).get("bytes")).longValue();
            capacityCheckedAt = System.currentTimeMillis();
        }
        return capacityBytes;
    }

    public void browser(String eventId, String requestId, String time, Object data) {
        Long user = SecurityUtils.getUserId();
        RightHandDiagnosticEvent existing = events
                .selectList(Wrappers.<RightHandDiagnosticEvent>lambdaQuery()
                        .eq(RightHandDiagnosticEvent::getRequestId, requestId)
                        .eq(RightHandDiagnosticEvent::getUserId, user)
                        .eq(RightHandDiagnosticEvent::getSource, "server")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (existing == null) {
            insert(
                    eventId,
                    requestId,
                    time,
                    "browser",
                    JSON.toJSONString(Map.of("browser", data, "capture", Map.of("serverResponseAvailable", false))));
            return;
        }
        JSONObject current = JSON.parseObject(existing.getDiagnosticJson());
        if (!current.containsKey("browser")) {
            current.put("browser", data);
            events.update(
                    null,
                    Wrappers.<RightHandDiagnosticEvent>lambdaUpdate()
                            .eq(RightHandDiagnosticEvent::getEventId, existing.getEventId())
                            .eq(RightHandDiagnosticEvent::getDiagnosticJson, existing.getDiagnosticJson())
                            .set(RightHandDiagnosticEvent::getDiagnosticJson, current.toJSONString()));
        }
    }

    public RightHandDiagnosticTrace trace(String key) {
        return traces.selectById(key);
    }

    public void saveTrace(String key, String requestId, String json) {
        RightHandDiagnosticTrace row = new RightHandDiagnosticTrace();
        row.setTaskKey(key);
        row.setRequestId(requestId);
        row.setRequestJson(json);
        row.setCreateTime(new Date());
        row.setCreateBy("system");
        try {
            traces.insert(row);
        } catch (DuplicateKeyException ignored) {
            traces.update(
                    null,
                    Wrappers.<RightHandDiagnosticTrace>lambdaUpdate()
                            .eq(RightHandDiagnosticTrace::getTaskKey, key)
                            .set(RightHandDiagnosticTrace::getRequestJson, json));
        }
    }

    public void deleteTrace(String key) {
        traces.deleteById(key);
    }
}
