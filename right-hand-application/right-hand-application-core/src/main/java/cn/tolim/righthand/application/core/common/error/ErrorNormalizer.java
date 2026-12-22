package cn.tolim.righthand.application.core.common.error;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.rule.ErrorRuleCache;
import cn.tolim.righthand.application.core.common.error.rule.ErrorRuleEngine;
import cn.tolim.righthand.application.core.common.error.rule.RightHandErrorLogService;
import cn.tolim.righthand.application.core.platform.domain.RightHandProviderErrorRule;
import cn.tolim.righthand.application.core.providerbalance.service.ProviderBalanceService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.util.UserFacingErrorMessage;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ErrorNormalizer {

    private final ErrorRuleCache errorRuleCache;
    private final ErrorRuleEngine errorRuleEngine;
    private final RightHandErrorLogService errorLogService;
    private final ErrorProviderResolver errorProviderResolver;
    private final ObjectProvider<ProviderBalanceService> providerBalanceServiceProvider;

    private static ErrorNormalizer INSTANCE;

    @PostConstruct
    public void init() {
        INSTANCE = this;
        log.info(Messages.get("log.application_core.common.error.error_normalizer.1"));
    }

    public static TaskErrorResult normalize(Throwable ex) {
        return normalize(null, null, null, ex);
    }

    public static TaskErrorResult normalize(String taskId, String providerCode, String modelCode, Throwable ex) {
        if (Objects.isNull(ex)) {
            return TaskErrorResult.of(TaskErrorCode.UNKNOWN);
        }
        ServiceException balanceException = findUserBalanceException(ex);
        if (Objects.nonNull(balanceException)) {
            return TaskErrorResult.of(
                    TaskErrorCode.valueOf(balanceException.getDetailMessage()), balanceException.getMessage());
        }
        Throwable current = ex;
        String selectedMessage = ex.getMessage();
        int selectedHttpStatus = -1;
        TaskErrorResult selected = null;
        for (int depth = 0; Objects.nonNull(current) && depth < 10; depth++) {
            if (current instanceof InterruptedException) {
                return TaskErrorResult.of(TaskErrorCode.TASK_INTERRUPTED, current.getMessage());
            }
            String message = current.getMessage();
            int currentHttpStatus = -1;
            if (current instanceof ServiceException serviceException) {
                TaskErrorResult explicit = TaskErrorSnapshot.read(serviceException.getTaskErrorJson());
                if (Objects.nonNull(explicit)) {
                    explicit.setRawMessage(
                            StrUtil.blankToDefault(serviceException.getDetailMessage(), serviceException.getMessage()));
                    return explicit;
                }
                message = StrUtil.blankToDefault(serviceException.getDetailMessage(), message);
                if (StrUtil.isNotBlank(serviceException.getDetailMessage())
                        && serviceException.getCode() != null
                        && serviceException.getCode() >= 100
                        && serviceException.getCode() <= 599) {
                    currentHttpStatus = serviceException.getCode();
                }
            }
            TaskErrorResult candidate = classify(providerCode, modelCode, currentHttpStatus, message);
            if (Objects.isNull(selected)
                    || TaskErrorPresentation.isGeneric(selected)
                    || TaskErrorPresentation.specificity(candidate) > TaskErrorPresentation.specificity(selected)) {
                selected = candidate;
                selectedMessage = message;
                selectedHttpStatus = currentHttpStatus;
            }
            current = current.getCause();
        }
        return normalize(taskId, providerCode, modelCode, selectedHttpStatus, selectedMessage);
    }

    public static TaskErrorResult normalizeByMessage(String rawMessage) {
        return normalize(null, null, null, -1, rawMessage);
    }

    public static TaskErrorResult classify(String providerCode, String modelCode, int httpStatus, String rawMessage) {
        if (StrUtil.isBlank(rawMessage)) {
            return TaskErrorResult.of(TaskErrorCode.UNKNOWN);
        }
        ErrorNormalizer self = INSTANCE;
        if (Objects.isNull(self)) {
            return classifyFallback(httpStatus, rawMessage);
        }
        return self.doNormalize(null, providerCode, modelCode, httpStatus, rawMessage, false);
    }

    public static TaskErrorResult classifyByMessage(String rawMessage) {
        return classify(null, null, -1, rawMessage);
    }

    public static TaskErrorResult normalize(
            String taskId, String providerCode, String modelCode, int httpStatus, String rawMessage) {
        if (StrUtil.isBlank(rawMessage)) {
            return TaskErrorResult.of(TaskErrorCode.UNKNOWN);
        }
        ErrorNormalizer self = INSTANCE;
        if (Objects.isNull(self)) {
            log.warn(Messages.get("log.application_core.common.error.error_normalizer.2"));
            return classifyFallback(httpStatus, rawMessage);
        }
        return self.doNormalize(taskId, providerCode, modelCode, httpStatus, rawMessage, true);
    }

    public static TaskErrorResult dryRun(String providerCode, String modelCode, int httpStatus, String rawMessage) {
        if (StrUtil.isBlank(rawMessage)) {
            return TaskErrorResult.of(TaskErrorCode.UNKNOWN);
        }
        ErrorNormalizer self = INSTANCE;
        if (Objects.isNull(self)) {
            return classifyFallback(httpStatus, rawMessage);
        }
        return self.doNormalize(null, providerCode, modelCode, httpStatus, rawMessage, false);
    }

    private TaskErrorResult doNormalize(
            String taskId,
            String providerCode,
            String modelCode,
            int httpStatus,
            String rawMessage,
            boolean recordSample) {
        String effectiveProviderCode = StrUtil.blankToDefault(providerCode, errorProviderResolver.resolve(modelCode));
        TaskErrorResult fallbackResult = classifyFallback(httpStatus, rawMessage);
        TaskErrorResult contractResult = ProviderErrorContract.classify(rawMessage);
        List<RightHandProviderErrorRule> rules = errorRuleCache.findEffective(effectiveProviderCode, modelCode);
        for (RightHandProviderErrorRule rule : rules) {
            if (errorRuleEngine.matches(rule, httpStatus, rawMessage)) {
                TaskErrorCode code = parseErrorCode(rule.getErrorCode());
                if (Objects.isNull(code)) {
                    log.warn(Messages.get(
                            "log.application_core.common.error.error_normalizer.3", rule.getId(), rule.getErrorCode()));
                    continue;
                }
                if (contractResult != null && !code.name().equals(contractResult.getErrorCode())) {
                    continue;
                }
                TaskErrorResult result = contractResult != null ? contractResult : TaskErrorResult.of(code, rawMessage);
                if (TaskErrorPresentation.specificity(fallbackResult) > TaskErrorPresentation.specificity(result)) {
                    continue;
                }
                if (StrUtil.isNotBlank(rule.getUserMessage()) && !usesProtectedUserMessage(code)) {
                    result.setUserMessage(rule.getUserMessage());
                }
                if (recordSample) {
                    errorLogService.recordHit(
                            effectiveProviderCode,
                            modelCode,
                            taskId,
                            httpStatus,
                            rawMessage,
                            rule.getId(),
                            code.name());
                    notifyProviderBalanceIfNeeded(code, effectiveProviderCode, modelCode, taskId);
                }
                return result;
            }
        }
        if (recordSample) {
            log.info(Messages.get(
                    "log.application_core.common.error.error_normalizer.4",
                    effectiveProviderCode,
                    rawMessage.length()));
            errorLogService.recordMiss(
                    effectiveProviderCode, modelCode, taskId, httpStatus, rawMessage, fallbackResult.getErrorCode());
            notifyProviderBalanceIfNeeded(
                    parseErrorCode(fallbackResult.getErrorCode()), effectiveProviderCode, modelCode, taskId);
        }
        return fallbackResult;
    }

    static TaskErrorResult classifyFallback(String rawMessage) {
        TaskErrorResult contract = ProviderErrorContract.classify(rawMessage);
        if (contract != null) return contract;
        String errorText = ProviderErrorContract.errorText(rawMessage);
        if (UserFacingErrorMessage.isIntegerTimestampError(errorText)) {
            return withUserMessage(
                    TaskErrorCode.USER_INPUT_INVALID, rawMessage, UserFacingErrorMessage.INTEGER_TIMESTAMP_ONLY);
        }
        String lower = StrUtil.nullToEmpty(errorText).toLowerCase(Locale.ROOT);
        String structuredCode = structuredErrorCode(rawMessage);
        if ("arrearage".equalsIgnoreCase(structuredCode)) {
            return TaskErrorResult.of(TaskErrorCode.MERCHANT_QUOTA_EXHAUSTED, rawMessage);
        }
        if (containsAny(
                lower,
                "提示词过长",
                "提示词太长",
                "提示词长度超",
                "prompt too long",
                "prompt is too long",
                "prompt length exceeds",
                "prompt exceeds")) {
            return withUserMessage(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    rawMessage,
                    Messages.get("error.application_core.common.error.error_normalizer.1"));
        }
        if (containsAny(
                lower,
                "context_length_exceeded",
                "context window exceeded",
                "maximum context length",
                "exceeds token limit",
                "input context is too long",
                "outofcontexterror",
                "range of input length",
                "total message token length",
                "single round file-content exceeds",
                "too long to be processed",
                "输入内容过长",
                "生成内容过长",
                "内容过长，请精简",
                "文本过长",
                "上下文过长",
                "超出上下文")) {
            return TaskErrorResult.of(TaskErrorCode.USER_INPUT_TOO_LONG, rawMessage);
        }
        if (containsAny(lower, "提示词不合规", "提示词违规", "提示词审核未通过", "提示词未通过", "提示词包含敏感", "文本审核未通过")) {
            return withUserMessage(
                    TaskErrorCode.UPSTREAM_CONTENT_FILTERED,
                    rawMessage,
                    Messages.get("error.application_core.common.error.error_normalizer.2"));
        }
        if (containsAny(lower, "参考图不合规", "参考图违规", "参考图审核未通过", "参考图未通过")) {
            return withUserMessage(
                    TaskErrorCode.UPSTREAM_CONTENT_FILTERED,
                    rawMessage,
                    Messages.get("error.application_core.common.error.error_normalizer.3"));
        }
        if (containsAny(lower, "提示词为空", "输入内容为空", "文本不能为空", "prompt is required", "empty prompt")) {
            return TaskErrorResult.of(TaskErrorCode.USER_INPUT_EMPTY, rawMessage);
        }
        if (containsAny(lower, "contain real person", "contains real person", "may contain real person", "参考图可能包含真人")) {
            return TaskErrorResult.of(TaskErrorCode.REAL_PERSON_RESTRICTED, rawMessage);
        }
        if (containsAny(lower, "input image", "input images", "reference image", "source image")
                && containsAny(
                        lower,
                        "sensitive",
                        "risk not pass",
                        "policy violation",
                        "content filter",
                        "moderation",
                        "audit illegal")) {
            return withUserMessage(
                    TaskErrorCode.UPSTREAM_CONTENT_FILTERED,
                    rawMessage,
                    Messages.get("error.application_core.common.error.error_normalizer.4"));
        }
        if (containsAny(lower, "prompt", "input text", "text input")
                && containsAny(
                        lower,
                        "sensitive",
                        "risk not pass",
                        "policy violation",
                        "content safety policy",
                        "content filter",
                        "moderation",
                        "audit illegal")) {
            return withUserMessage(
                    TaskErrorCode.UPSTREAM_CONTENT_FILTERED,
                    rawMessage,
                    Messages.get("error.application_core.common.error.error_normalizer.5"));
        }
        if (containsAny(lower, "auditsubmitillegal", "audit submit illegal")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_CONTENT_FILTERED, rawMessage);
        }
        if (containsAny(lower, "no available compatible accounts", "no compatible account", "当前模型暂时不可用")) {
            return TaskErrorResult.of(TaskErrorCode.MODEL_ACCOUNT_UNAVAILABLE, rawMessage);
        }
        if (containsAny(
                lower,
                "image queue is full",
                "video queue is full",
                "service busy",
                "no available server",
                "system memory overloaded",
                "server overloaded",
                "模型任务较多")) {
            return TaskErrorResult.of(TaskErrorCode.PROVIDER_BUSY, rawMessage);
        }
        if (containsAny(
                lower,
                "content_policy_violation",
                "unable to generate this content",
                "blocked by safety",
                "blocked by the content safety policy",
                "violates the content safety policy",
                "sensitive content",
                "内容未通过审核",
                "内容未通过安全校验",
                "内容不合规",
                "内容违规",
                "内容审核未通过")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_CONTENT_FILTERED, rawMessage);
        }
        if (containsAny(
                lower,
                "accountoverdueerror",
                "overdue balance",
                "serviceoverdue",
                "arrearage",
                "in arrears",
                "arrears",
                "has been isolated",
                "top up the account",
                "account is overdue",
                "account is in good standing")) {
            return TaskErrorResult.of(TaskErrorCode.MERCHANT_QUOTA_EXHAUSTED, rawMessage);
        }
        if (containsAny(
                lower,
                "free quota exhausted",
                "free quota has been exhausted",
                "free tier of the model has been exhausted",
                "freetieronly",
                "free allocated quota")) {
            return TaskErrorResult.of(TaskErrorCode.PROVIDER_FREE_TIER_EXHAUSTED, rawMessage);
        }
        if (containsAny(
                lower,
                "insufficient balance",
                "balance insufficient",
                "account balance is insufficient",
                "credit balance is insufficient",
                "上游账户余额不足",
                "供应商余额不足")) {
            return TaskErrorResult.of(TaskErrorCode.PROVIDER_BALANCE_INSUFFICIENT, rawMessage);
        }
        if (containsAny(
                        lower,
                        "insufficient credits",
                        "insufficient user quota",
                        "remaining quota",
                        "quota exhausted",
                        "quota exceeded",
                        "reached the set inference limit",
                        "safe experience mode",
                        "模型服务额度不足",
                        "模型余额不足")
                || Objects.equals(lower.trim(), "余额不足")) {
            return TaskErrorResult.of(TaskErrorCode.PROVIDER_QUOTA_EXHAUSTED, rawMessage);
        }
        if (containsAny(
                lower,
                "not available for your current group",
                "model access denied",
                "you do not have access to this model",
                "you do not have access to the model")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_MODEL_ACCESS_DENIED, rawMessage);
        }
        if (containsAny(
                lower,
                "invalid api key",
                "incorrect api key",
                "api key not valid",
                "unauthorized",
                "authentication failed",
                "invalid credential",
                "access denied",
                "signaturedoesnotmatch",
                "invalidaccesskeyid",
                "上游账户或权限不可用")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_AUTH_INVALID, rawMessage);
        }
        if (containsAny(
                lower,
                "rate limit exceeded",
                "too many requests",
                "request limit exceeded",
                "throttling",
                "ratelimitexceeded")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_RATE_LIMITED, rawMessage);
        }
        if (containsAny(lower, "清晰度不支持", "画面比例不支持", "分辨率不支持")) {
            return TaskErrorResult.of(TaskErrorCode.USER_INPUT_INVALID, rawMessage);
        }
        if (containsAny(
                lower,
                "invalid value for 'size'",
                "invalid value for `size`",
                "unsupported image size",
                "image dimensions",
                "maximum edge length",
                "both edges must be multiples of",
                "long edge to short edge ratio",
                "total pixels must be",
                "mask and image must be the same size",
                "图片尺寸不符合要求")) {
            return TaskErrorResult.of(TaskErrorCode.USER_IMAGE_RESOLUTION_INVALID, rawMessage);
        }
        if (containsAny(
                lower,
                "unsupported image format",
                "unsupported file format",
                "invalid image format",
                "image format is not supported",
                "mask must contain an alpha channel",
                "文件格式不支持",
                "图片格式不支持")) {
            return TaskErrorResult.of(TaskErrorCode.USER_FILE_FORMAT_INVALID, rawMessage);
        }
        if (containsAny(
                lower,
                "payload too large",
                "request entity too large",
                "image is too large",
                "image too large",
                "file too large",
                "maximum payload size",
                "less than 50mb",
                "less than 50 mb",
                "文件过大",
                "图片过大")) {
            return TaskErrorResult.of(TaskErrorCode.USER_FILE_TOO_LARGE, rawMessage);
        }
        if (containsAny(
                lower,
                "image is too blurry",
                "image is unclear",
                "clear enough for a human",
                "watermarks or logos",
                "watermark or logo",
                "图片无法识别",
                "图片不清晰",
                "图片含水印")) {
            return TaskErrorResult.of(TaskErrorCode.USER_IMAGE_QUALITY_INVALID, rawMessage);
        }
        if (containsAny(
                lower,
                "start_image parameter is required",
                "multiple images, but mode was omitted",
                "current model does not support",
                "transparent background is not supported",
                "transparent backgrounds aren't supported",
                "input_fidelity is not supported",
                "input_fidelity cannot be set",
                "invalid value for 'quality'",
                "invalid value for `quality`",
                "invalid value for 'output_compression'",
                "invalid value for `output_compression`",
                "当前参数不受模型支持",
                "当前模型不支持")) {
            return TaskErrorResult.of(TaskErrorCode.MODEL_PARAMETER_INCOMPATIBLE, rawMessage);
        }
        if (containsAny(
                lower,
                "private ip address not allowed",
                "must be a public http",
                "download input image failed",
                "参考文件地址不可访问",
                "素材读取超时",
                "素材下载超时",
                "素材读取失败",
                "素材文件不可用",
                "参考图读取失败",
                "原图读取失败",
                "蒙版读取失败",
                "文件读取失败")) {
            return TaskErrorResult.of(TaskErrorCode.USER_FILE_DOWNLOAD_FAILED, rawMessage);
        }
        if (containsAny(lower, "上游未返回任务标识、url或文本结果", "模型返回为空", "合成为空", "no image url", "no video url", "模型未返回有效结果")) {
            return TaskErrorResult.of(TaskErrorCode.RESULT_INVALID, rawMessage);
        }
        if (containsAny(lower, "输出格式异常", "模型格式异常", "模型返回异常", "拆分内容异常", "拆分内容缺失", "拆分顺序异常", "拆分格式异常")) {
            return TaskErrorResult.of(TaskErrorCode.RESULT_FORMAT_INVALID, rawMessage);
        }
        if (containsAny(
                        lower,
                        "unknownhostexception",
                        "connection reset",
                        "unexpected end of file",
                        "could not connect",
                        "connection refused",
                        "模型网络异常")
                || lower.trim().startsWith("<!doctype html")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_NETWORK_ERROR, rawMessage);
        }
        if (containsAny(
                lower, "context deadline exceeded", "read timed out", "connect timed out", "request timeout", "任务超时")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_TIMEOUT, rawMessage);
        }
        if (containsAny(
                lower,
                "comfyui is not reachable",
                "image generation is not enabled",
                "model service is not open",
                "requested resource not granted",
                "resource not granted",
                "model unavailable",
                "model is offline")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_SERVICE_NOT_OPEN, rawMessage);
        }
        if (containsAny(
                lower,
                "error updating database",
                "error querying database",
                "could not open jdbc connection",
                "data truncation",
                "sqlsyntaxerrorexception",
                "任务数据处理异常")) {
            return TaskErrorResult.of(TaskErrorCode.PERSIST_FAILED, rawMessage);
        }
        if (containsAny(lower, "oss 持久化失败", "oss persistence failed", "文件存储失败")) {
            return TaskErrorResult.of(TaskErrorCode.OSS_PERSIST_FAILED, rawMessage);
        }
        if (containsAny(lower, "服务重启中断", "interrupted", "任务被中断")) {
            return TaskErrorResult.of(TaskErrorCode.TASK_INTERRUPTED, rawMessage);
        }
        if (lower.matches("^http\\s+(401|403)(?:\\D.*)?$")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_AUTH_INVALID, rawMessage);
        }
        if (lower.matches("^http\\s+404(?:\\D.*)?$")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_SERVICE_NOT_OPEN, rawMessage);
        }
        if (lower.matches("^http\\s+429(?:\\D.*)?$")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_RATE_LIMITED, rawMessage);
        }
        if (lower.matches("^http\\s+5\\d{2}(?:\\D.*)?$")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_SERVER_ERROR, rawMessage);
        }
        if (lower.matches("^http\\s+400(?:\\D.*)?$")) {
            return TaskErrorResult.of(TaskErrorCode.UPSTREAM_BAD_REQUEST, rawMessage);
        }
        return TaskErrorResult.of(TaskErrorCode.AI_GENERATION_FAILED, rawMessage);
    }

    private static TaskErrorResult classifyFallback(int httpStatus, String rawMessage) {
        TaskErrorResult messageResult = classifyFallback(rawMessage);
        if (!TaskErrorPresentation.isGeneric(messageResult)) {
            return messageResult;
        }
        TaskErrorCode statusCode = switch (httpStatus) {
            case 402 -> TaskErrorCode.MERCHANT_QUOTA_EXHAUSTED;
            case 401, 403 -> TaskErrorCode.UPSTREAM_AUTH_INVALID;
            case 404 -> TaskErrorCode.UPSTREAM_SERVICE_NOT_OPEN;
            case 429 -> TaskErrorCode.UPSTREAM_RATE_LIMITED;
            case 400 -> TaskErrorCode.UPSTREAM_BAD_REQUEST;
            default -> httpStatus >= 500 && httpStatus <= 599 ? TaskErrorCode.UPSTREAM_SERVER_ERROR : null;
        };
        return statusCode == null ? messageResult : TaskErrorResult.of(statusCode, rawMessage);
    }

    private static boolean containsAny(String value, String... keywords) {
        for (String keyword : keywords) {
            if (value.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static String structuredErrorCode(String rawMessage) {
        if (StrUtil.isBlank(rawMessage)) {
            return null;
        }
        try {
            JSONObject root = JSON.parseObject(rawMessage);
            String code = root.getString("code");
            if (StrUtil.isNotBlank(code)) {
                return code;
            }
            JSONObject error = root.getJSONObject("error");
            return error == null ? null : error.getString("code");
        } catch (Exception ignored) {
            return null;
        }
    }

    private static TaskErrorResult withUserMessage(TaskErrorCode code, String rawMessage, String userMessage) {
        TaskErrorResult result = TaskErrorResult.of(code, rawMessage);
        result.setUserMessage(userMessage);
        return result;
    }

    private static ServiceException findUserBalanceException(Throwable throwable) {
        Throwable current = throwable;
        int depth = 0;
        while (Objects.nonNull(current) && depth < 10) {
            if (current instanceof ServiceException serviceException) {
                String marker = serviceException.getDetailMessage();
                if (Objects.equals(marker, TaskErrorCode.USER_BALANCE_NOT_ENOUGH.name())
                        || Objects.equals(marker, TaskErrorCode.USER_PREHOLD_BALANCE_NOT_ENOUGH.name())) {
                    return serviceException;
                }
            }
            current = current.getCause();
            depth++;
        }
        return null;
    }

    public static boolean usesProtectedUserMessage(TaskErrorCode code) {
        return switch (code) {
            case MERCHANT_QUOTA_EXHAUSTED,
                    PROVIDER_FREE_TIER_EXHAUSTED,
                    PROVIDER_QUOTA_EXHAUSTED,
                    PROVIDER_BALANCE_INSUFFICIENT,
                    UPSTREAM_AUTH_INVALID,
                    UPSTREAM_SERVICE_NOT_OPEN,
                    UPSTREAM_MODEL_ACCESS_DENIED,
                    UPSTREAM_MODEL_UNAVAILABLE,
                    MODEL_ACCOUNT_UNAVAILABLE,
                    PROVIDER_BUSY,
                    UPSTREAM_RATE_LIMITED,
                    UPSTREAM_TIMEOUT,
                    UPSTREAM_NETWORK_ERROR,
                    UPSTREAM_SERVER_ERROR,
                    UPSTREAM_BAD_REQUEST -> true;
            default -> false;
        };
    }

    private TaskErrorCode parseErrorCode(String name) {
        if (StrUtil.isBlank(name)) {
            return null;
        }
        try {
            return TaskErrorCode.valueOf(name.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void notifyProviderBalanceIfNeeded(
            TaskErrorCode code, String providerCode, String modelCode, String taskId) {
        if (code != TaskErrorCode.PROVIDER_BALANCE_INSUFFICIENT || StrUtil.isBlank(providerCode)) {
            return;
        }
        try {
            ProviderBalanceService service = providerBalanceServiceProvider.getIfAvailable();
            if (service != null) service.handleBalanceError(providerCode, modelCode, taskId);
        } catch (Exception ex) {
            log.error(Messages.get("log.application_core.common.error.error_normalizer.5", providerCode, taskId), ex);
        }
    }
}
