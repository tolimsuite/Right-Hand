package cn.tolim.righthand.application.core.media.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import cn.tolim.righthand.application.core.media.dto.ViduCallbackContext;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ViduCallbackSignatureUtil;
import cn.tolim.righthand.application.core.media.provider.ViduCallbackSupport;
import cn.tolim.righthand.application.core.media.provider.ViduResultUrlResolver;
import cn.tolim.righthand.application.core.media.provider.ViduStatusMapper;
import cn.tolim.righthand.application.core.media.service.TaskCompletionService;
import cn.tolim.righthand.application.core.media.service.ViduCallbackService;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandMediaTaskService;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ViduCallbackServiceImpl implements ViduCallbackService {

    private static final String NONCE_CACHE_PREFIX = "vidu:callback:nonce:";
    private static final int NONCE_TTL_MINUTES = 30;
    private static final String HTTP_METHOD_POST = "POST";
    private static final String HEADER_DATE = "Date";
    private static final long SIGNATURE_DATE_SKEW_MS = 15L * 60L * 1000L;

    private final IRightHandMediaTaskService rightHandMediaTaskService;
    private final TaskCompletionService taskCompletionService;
    private final IAiModelConfigService aiModelConfigService;
    private final RedisCache redisCache;

    private final cn.tolim.righthand.application.core.media.service.TaskDispatchService taskDispatchService;

    @Override
    public void handleViduCallback(String rawBody, ViduCallbackContext context) {
        try {
            handleCallback(rawBody, context);
        } catch (Exception ex) {
            log.error(Messages.get("log.application_core.media.service.impl.vidu_callback_service_impl.1"), ex);
        }
    }

    private void handleCallback(String rawBody, ViduCallbackContext context) {
        JsonNode root = ProviderResponseHelper.readTree(rawBody);
        if (root == null) {
            log.warn(Messages.get("log.application_core.media.service.impl.vidu_callback_service_impl.2"));
            return;
        }
        String providerTaskId = ProviderResponseHelper.readText(
                root,
                ViduConstants.JSON_ID,
                ViduConstants.JSON_TASK_ID,
                ViduConstants.JSON_PATH_DATA_ID,
                ViduConstants.JSON_PATH_DATA_TASK_ID,
                ViduConstants.JSON_PATH_OUTPUT_TASK_ID);
        if (StrUtil.isBlank(providerTaskId)) {
            log.warn(Messages.get("log.application_core.media.service.impl.vidu_callback_service_impl.3"));
            return;
        }

        RightHandMediaTask task = findActiveTask(providerTaskId);
        if (task == null) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.vidu_callback_service_impl.4", providerTaskId));
            return;
        }
        AiModelConfigVo modelConfig = resolveModelConfig(task.getModelName(), task.getUserId());
        if (!isExpectedProvider(modelConfig) || StrUtil.isBlank(modelConfig.getApiKey())) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.vidu_callback_service_impl.5",
                    task.getId(),
                    task.getModelName()));
            return;
        }

        String callbackUrl = ViduCallbackSupport.resolveCallbackUrlForSubmission(modelConfig);
        if (StrUtil.isBlank(callbackUrl)) {
            log.warn(
                    Messages.get("log.application_core.media.service.impl.vidu_callback_service_impl.6", task.getId()));
            return;
        }
        if (!verifySignature(context, callbackUrl, modelConfig.getApiKey())) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.vidu_callback_service_impl.7",
                    task.getId(),
                    providerTaskId));
            return;
        }

        String state = ProviderResponseHelper.readText(
                root,
                ViduConstants.JSON_STATE,
                ViduConstants.JSON_STATUS,
                ViduConstants.JSON_TASK_STATUS,
                ViduConstants.JSON_PATH_DATA_STATE,
                ViduConstants.JSON_PATH_DATA_STATUS,
                ViduConstants.JSON_PATH_DATA_TASK_STATUS,
                ViduConstants.JSON_PATH_OUTPUT_TASK_STATUS);
        String errCode = ProviderResponseHelper.readText(
                root, ViduConstants.JSON_ERR_CODE, ViduConstants.JSON_PATH_DATA_ERR_CODE);
        if (!ViduStatusMapper.isKnownState(state)) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.vidu_callback_service_impl.8", task.getId(), state));
            return;
        }
        String normalized = ViduStatusMapper.normalizeStatus(state);
        if (!isTerminal(normalized)) {
            taskDispatchService.markUpstreamProgress(task);
            log.info(Messages.get(
                    "log.application_core.media.service.impl.vidu_callback_service_impl.9", task.getId(), state));
            return;
        }

        String resultUrl = ViduResultUrlResolver.resolve(root);
        if (MediaTaskStatus.SUCCEEDED.name().equals(normalized) && StrUtil.isBlank(resultUrl)) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.vidu_callback_service_impl.10", task.getId()));
            return;
        }

        String nonce = context == null ? null : context.getHeader(ViduConstants.HDR_REQUEST_NONCE);
        if (!checkAndStoreNonce(nonce)) {
            log.info(Messages.get(
                    "log.application_core.media.service.impl.vidu_callback_service_impl.11", task.getId()));
            return;
        }

        String error = ProviderResponseHelper.readText(
                root,
                ViduConstants.JSON_PATH_ERROR_MESSAGE,
                ViduConstants.JSON_PATH_ERROR_MSG,
                ViduConstants.JSON_ERROR,
                ViduConstants.JSON_MESSAGE,
                ViduConstants.JSON_PATH_DATA_ERROR,
                ViduConstants.JSON_PATH_DATA_MESSAGE);
        if (StrUtil.isNotBlank(errCode)) {
            error = StrUtil.isBlank(error) ? errCode : errCode + ":" + error;
        }
        ProviderTaskResult taskResult = ProviderTaskResult.builder()
                .status(normalized)
                .resultUrl(resultUrl)
                .errorMessage(error)
                .rawResponse(rawBody)
                .querySuccessful(Boolean.TRUE)
                .providerStatus(state)
                .terminalConfirmed(Boolean.TRUE)
                .build();
        boolean completed = taskCompletionService.completeTask(task.getId(), taskResult);
        log.info(Messages.get(
                "log.application_core.media.service.impl.vidu_callback_service_impl.12",
                task.getId(),
                normalized,
                completed));
    }

    private RightHandMediaTask findActiveTask(String providerTaskId) {
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(
                RightHandMediaTask::getId,
                RightHandMediaTask::getModelName,
                RightHandMediaTask::getProtocol,
                RightHandMediaTask::getProviderTaskId,
                RightHandMediaTask::getStatus,
                RightHandMediaTask::getUserId);
        wrapper.eq(RightHandMediaTask::getProviderTaskId, providerTaskId);
        wrapper.in(RightHandMediaTask::getProtocol, ViduConstants.PROTOCOL_IMAGE, ViduConstants.PROTOCOL_VIDEO);
        wrapper.in(
                RightHandMediaTask::getStatus,
                MediaTaskStatus.WAIT_CALLBACK.name(),
                MediaTaskStatus.WAIT_POLL.name(),
                MediaTaskStatus.PROCESSING.name());
        wrapper.last("LIMIT 1");
        return rightHandMediaTaskService.list(wrapper).stream().findFirst().orElse(null);
    }

    private AiModelConfigVo resolveModelConfig(String modelCode, Long userId) {
        if (StrUtil.isBlank(modelCode)) {
            return null;
        }
        try {
            return aiModelConfigService.selectByModelCodeForUser(modelCode, userId);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.vidu_callback_service_impl.13",
                    modelCode,
                    userId,
                    ex.getMessage()));
            return null;
        }
    }

    private boolean isExpectedProvider(AiModelConfigVo modelConfig) {
        return modelConfig != null
                && Objects.equals(
                        ViduConstants.PROVIDER_CODE,
                        StrUtil.trimToEmpty(modelConfig.getProviderCode()).toLowerCase(Locale.ROOT));
    }

    private boolean verifySignature(ViduCallbackContext context, String callbackUrl, String secretKey) {
        if (context == null) {
            return false;
        }
        String date = context.getHeader(HEADER_DATE);
        if (!isDateFresh(date)) {
            return false;
        }
        if (!Objects.equals(
                ViduConstants.HMAC_ALGORITHM_VALUE,
                StrUtil.trim(context.getHeader(ViduConstants.HDR_HMAC_ALGORITHM)))) {
            return false;
        }
        if (!Objects.equals(
                ViduConstants.CALLBACK_ACCESS_KEY,
                StrUtil.trim(context.getHeader(ViduConstants.HDR_HMAC_ACCESS_KEY)))) {
            return false;
        }
        String signedHeaders = context.getHeader(ViduConstants.HDR_HMAC_SIGNED_HEADERS);
        if (!containsSignedHeader(signedHeaders, ViduConstants.HDR_REQUEST_NONCE)) {
            return false;
        }
        return ViduCallbackSignatureUtil.verify(
                HTTP_METHOD_POST,
                callbackUrl,
                date,
                signedHeaders,
                context.getHeader(ViduConstants.HDR_HMAC_SIGNATURE),
                secretKey,
                context::getHeader);
    }

    private boolean containsSignedHeader(String signedHeaders, String requiredHeader) {
        if (StrUtil.hasBlank(signedHeaders, requiredHeader)) {
            return false;
        }
        for (String header : signedHeaders.split(";")) {
            if (requiredHeader.equalsIgnoreCase(StrUtil.trim(header))) {
                return true;
            }
        }
        return false;
    }

    private boolean isDateFresh(String date) {
        if (StrUtil.isBlank(date)) {
            return false;
        }
        try {
            long requestMillis = ZonedDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME)
                    .toInstant()
                    .toEpochMilli();
            return Math.abs(System.currentTimeMillis() - requestMillis) <= SIGNATURE_DATE_SKEW_MS;
        } catch (Exception ex) {
            log.warn(Messages.get("log.application_core.media.service.impl.vidu_callback_service_impl.14", date));
            return false;
        }
    }

    private boolean isTerminal(String status) {
        return MediaTaskStatus.SUCCEEDED.name().equals(status)
                || MediaTaskStatus.FAILED.name().equals(status);
    }

    private boolean checkAndStoreNonce(String nonce) {
        if (StrUtil.isBlank(nonce)) {
            return false;
        }
        String key = NONCE_CACHE_PREFIX + DigestUtil.sha256Hex(nonce);
        try {
            return redisCache.setCacheObjectIfAbsent(key, "1", NONCE_TTL_MINUTES, TimeUnit.MINUTES);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.service.impl.vidu_callback_service_impl.15", ex.getMessage()));
            return false;
        }
    }
}
