package cn.tolim.righthand.application.core.media.provider.audio;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OfficialAudioProtocolSupport {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("media-upstream-anomaly");
    private final OfficialAudioContractRegistry contracts;
    private final OfficialAudioTransport transport;
    private final OfficialAudioResponseCodec codec;
    private final OfficialAudioInputService inputs;
    private final OfficialAudioArtifacts artifacts;
    private final OfficialAudioResourceService resources;
    private final OfficialAudioInlineInputs inlineInputs;
    private final cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper tasks;
    private final cn.tolim.righthand.application.core.platform.mapper.RightHandMediaResultMapper results;
    private final org.redisson.api.RedissonClient redis;
    private final org.springframework.transaction.PlatformTransactionManager transactions;

    public boolean synchronous(AiModelConfigVo config, MediaAudioGenerateRequest request) {
        var contract = contracts.contract(OfficialAudioContractRegistry.operation(config));
        if (!contract.path("async").asBoolean()) return true;
        return contract.path("vendor").asText().equals("sonilo")
                && java.util.Set.of("/v1/text-to-music", "/v1/video-to-music")
                        .contains(contract.path("path").asText())
                && (request.getOptions() == null
                        || !"async".equals(request.getOptions().get("mode")));
    }

    public void validate(String vendor, AiModelConfigVo config, MediaAudioGenerateRequest request, boolean metadata) {
        if (request.isPreviewMode())
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_protocol_support.1"));
        var plan = contracts.prepare(vendor, config, request);
        if (plan.adminOnly() && !"operator_official_audio".equals(request.getBizTaskType()))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_protocol_support.2"));
        resources.validate(config, request, plan);
        transport.validateConfiguration(config, plan);
        if (metadata) {
            inlineInputs.stage(request);
            plan = contracts.prepare(vendor, config, request);
        }
        if (metadata
                && java.util.Set.of("mureka.post.song_stem", "mureka.post.song_describe")
                        .contains(plan.operation())
                && plan.body().get("url") instanceof String value
                && value.startsWith("data:")) {
            Map<String, Object> options = new java.util.LinkedHashMap<>(request.getOptions());
            options.put("url", artifacts.stageMurekaDataUrl(value));
            request.setOptions(options);
            plan = contracts.prepare(vendor, config, request);
        }
        if (metadata && "seed".equals(vendor) && plan.body().get("references") instanceof java.util.List<?> refs) {
            boolean changed = false;
            for (Object value : refs)
                if (value instanceof Map<?, ?> raw) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> ref = (Map<String, Object>) raw;
                    for (String kind : java.util.List.of("audio", "image"))
                        if (ref.get(kind + "_data") instanceof String encoded) {
                            String url = artifacts.stageReference(encoded, kind.equals("image"));
                            ref.remove(kind + "_data");
                            ref.put(kind + "_url", url);
                            changed = true;
                        }
                }
            if (changed) {
                Map<String, Object> options = new java.util.LinkedHashMap<>(request.getOptions());
                options.put("references", refs);
                request.setOptions(options);
                plan = contracts.prepare(vendor, config, request);
            }
        }
        var contract = contracts.contract(plan.operation());
        if (contract.path("async").asBoolean())
            ProviderEndpointUtils.normalizeTaskQueryTemplate(config.getTaskQuerySuffix());
        request.setVerifiedAudioBillingInput(inputs.prepare(config, request, plan, metadata));
    }

    public ProviderSubmitResult submit(String vendor, AiModelConfigVo config, MediaAudioGenerateRequest request) {
        var plan = contracts.prepare(vendor, config, request);
        inlineInputs.materialize(plan.body(), request);
        var response = transport.submit(config, plan, contracts.contract(plan.operation()));
        var result = codec.submit(response, plan);
        resources.record(config, request, plan, result);
        return result;
    }

    public ProviderTaskResult query(String vendor, AiModelConfigVo config, String taskId) {
        org.redisson.api.RLock lock = null;
        boolean locked = false;
        try {
            var rows = tasks.selectList(com.baomidou.mybatisplus.core.toolkit.Wrappers
                    .<cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask>lambdaQuery()
                    .eq(
                            cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask
                                    ::getProviderTaskId,
                            taskId)
                    .eq(
                            cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask::getModelName,
                            config.getModelCode())
                    .last("LIMIT 2"));
            if (rows.size() != 1)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.audio.official_audio_protocol_support.3"));
            var task = rows.get(0);
            lock = redis.getLock("right-hand:media:official-audio:query:" + task.getId());
            locked = lock.tryLock();
            if (!locked) return unavailable();
            var stored = readCompletedManifest(task.getId());
            if (stored != null) return stored;
            var result = codec.query(
                    vendor,
                    transport.queryTask(config, taskId),
                    contracts
                            .contract(OfficialAudioContractRegistry.operation(config))
                            .path("resultKind")
                            .asText("audio"));
            if ("SUCCEEDED".equals(result.getStatus())
                    && "sonilo.post.video_analysis".equals(OfficialAudioContractRegistry.operation(config))
                    && task.getBillingSnapshotJson() != null) {
                var snapshot = com.alibaba.fastjson2.JSON.parseObject(
                        task.getBillingSnapshotJson(),
                        cn.tolim.righthand.application.core.billing.model.BillingSnapshot.class);
                if (snapshot.getRequestParams() != null
                        && snapshot.getRequestParams().get("inputVideoSeconds") instanceof Number seconds) {
                    Map<String, Object> usage = result.getUsage() == null
                            ? new java.util.LinkedHashMap<>()
                            : new java.util.LinkedHashMap<>(result.getUsage());
                    int count = snapshot.getRequestParams().get("outputCount") instanceof Number n ? n.intValue() : 1;
                    usage.put(
                            "actualDuration",
                            new java.math.BigDecimal(seconds.toString()).multiply(java.math.BigDecimal.valueOf(count)));
                    result.setUsage(usage);
                }
            }
            if ("SUCCEEDED".equals(result.getStatus())
                    && result.getAudioOutputs() != null
                    && !result.getAudioOutputs().isEmpty()) {
                var first = result.getAudioOutputs().get(0);
                Map<String, Object> details = first.getMetadata() == null
                        ? new java.util.LinkedHashMap<>()
                        : new java.util.LinkedHashMap<>(first.getMetadata());
                details.put("officialAudioComplete", true);
                details.put("officialAudioUsage", result.getUsage());
                first.setMetadata(details);
                new org.springframework.transaction.support.TransactionTemplate(transactions)
                        .executeWithoutResult(status -> {
                            AudioResultManifestSupport.persist(task, result.getAudioOutputs(), results);
                            if ("mureka".equals(vendor))
                                resources.recordOutputs(
                                        config.getProviderId(), task.getUserId(), result.getAudioOutputs());
                        });
            }
            return result;
        } catch (Exception ex) {
            String reason = ex instanceof ServiceException
                    ? cn.tolim.righthand.application.core.media.provider.ProviderErrorSanitizer.safeMessage(
                            ex.getMessage(),
                            Messages.get(
                                    "error.application_core.media.provider.audio.official_audio_protocol_support.4"))
                    : "音频任务查询或归档异常";
            LOG.warn(
                    "official audio query/archive unavailable, provider={}, model={}, task={}, errorType={}, reason={}",
                    vendor,
                    config.getModelCode(),
                    taskId,
                    ex.getClass().getSimpleName(),
                    reason);
            return unavailable();
        } finally {
            if (locked && lock != null && lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    private ProviderTaskResult unavailable() {
        return ProviderTaskResult.builder()
                .status("PROCESSING")
                .querySuccessful(false)
                .terminalConfirmed(false)
                .errorMessage(
                        Messages.get("error.application_core.media.provider.audio.official_audio_protocol_support.4"))
                .build();
    }

    @SuppressWarnings("unchecked")
    private ProviderTaskResult readCompletedManifest(Long taskId) {
        var rows = results.selectList(com.baomidou.mybatisplus.core.toolkit.Wrappers
                .<cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaResult>lambdaQuery()
                .eq(cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaResult::getTaskId, taskId)
                .orderByAsc(
                        cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaResult
                                ::getResultIndex));
        if (rows.isEmpty()) return null;
        java.util.List<cn.tolim.righthand.application.core.media.provider.AudioOutputItem> items =
                new java.util.ArrayList<>();
        for (var row : rows) {
            if (row.getOssUrl() == null || row.getMetadataJson() == null) return null;
            var item = com.alibaba.fastjson2.JSON.parseObject(
                    row.getMetadataJson(), cn.tolim.righthand.application.core.media.provider.AudioOutputItem.class);
            if (item == null) return null;
            item.setUrl(row.getOssUrl());
            items.add(item);
        }
        Map<String, Object> metadata = items.get(0).getMetadata();
        if (metadata == null || !Boolean.TRUE.equals(metadata.get("officialAudioComplete"))) return null;
        Map<String, Object> usage =
                metadata.get("officialAudioUsage") instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
        return ProviderTaskResult.builder()
                .status("SUCCEEDED")
                .querySuccessful(true)
                .terminalConfirmed(true)
                .providerStatus("succeeded")
                .resultUrl(items.get(0).getUrl())
                .audioOutputs(items)
                .usage(usage)
                .build();
    }
}
