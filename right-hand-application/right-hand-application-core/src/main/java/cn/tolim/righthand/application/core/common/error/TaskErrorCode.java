package cn.tolim.righthand.application.core.common.error;

public enum TaskErrorCode {
    USER_PREHOLD_BALANCE_NOT_ENOUGH("USER", "BALANCE", "账户余额不足", true),

    USER_BALANCE_NOT_ENOUGH("USER", "BALANCE", "账户余额不足", true),

    USER_INPUT_INVALID("USER", "USER_INPUT", "部分生成设置有误，检查后重试", false),

    USER_CONTENT_VIOLATION("USER", "USER_INPUT", "内容可能不符合规范，调整后重试", false),

    USER_FILE_FORMAT_INVALID("USER", "USER_INPUT", "暂不支持该文件格式，更换后重试", false),

    USER_FILE_TOO_LARGE("USER", "USER_INPUT", "文件过大，压缩后重新上传", false),

    USER_FILE_DOWNLOAD_FAILED("USER", "USER_INPUT", "文件读取失败，重新上传后重试", false),

    USER_IMAGE_RESOLUTION_INVALID("USER", "USER_INPUT", "图片尺寸不符合要求，更换后重试", false),

    USER_IMAGE_QUALITY_INVALID("USER", "USER_INPUT", "图片内容无法识别，更换后重试", false),

    USER_AUDIO_INVALID("USER", "USER_INPUT", "音频无法处理，更换后重试", false),

    USER_VIDEO_INVALID("USER", "USER_INPUT", "视频无法处理，更换后重试", false),

    USER_INPUT_EMPTY("USER", "USER_INPUT", "补充生成内容后再试", false),

    USER_INPUT_TOO_LONG("USER", "USER_INPUT", "生成内容过长，精简后重试", false),
    MERCHANT_QUOTA_EXHAUSTED("MERCHANT", "QUOTA", "模型额度不足，请联系管理员", false),

    PROVIDER_FREE_TIER_EXHAUSTED("PROVIDER", "QUOTA", "模型额度不足，请联系管理员", false),

    PROVIDER_QUOTA_EXHAUSTED("PROVIDER", "QUOTA", "模型额度不足，请联系管理员", false),

    PROVIDER_BALANCE_INSUFFICIENT("PROVIDER", "QUOTA", "模型额度不足，请联系管理员", false),
    UPSTREAM_AUTH_INVALID("PROVIDER", "UPSTREAM_TECH", "当前生成服务暂不可用", false),

    UPSTREAM_SERVICE_NOT_OPEN("PROVIDER", "UPSTREAM_TECH", "当前生成服务暂不可用", false),

    UPSTREAM_MODEL_ACCESS_DENIED("PROVIDER", "UPSTREAM_TECH", "当前生成账号无权使用所选模型，请更换模型或联系管理员检查授权", false),
    UPSTREAM_MODEL_UNAVAILABLE("PROVIDER", "UPSTREAM_TECH", "所选模型当前没有可用生成渠道，请更换模型或联系管理员", false),

    MODEL_ACCOUNT_UNAVAILABLE("PROVIDER", "UPSTREAM_TECH", "当前生成服务暂不可用", false),

    PROVIDER_BUSY("PROVIDER", "UPSTREAM_TECH", "当前生成任务较多，稍后重试", true),
    UPSTREAM_STREAM_INTERRUPTED("PROVIDER", "UPSTREAM_TECH", "模型回复中断，请继续处理", true),

    UPSTREAM_RATE_LIMITED("PROVIDER", "UPSTREAM_TECH", "当前生成任务较多，稍后重试", true),

    UPSTREAM_TIMEOUT("PROVIDER", "UPSTREAM_TECH", "本次生成等待超时，重新生成", true),

    UPSTREAM_NETWORK_ERROR("PROVIDER", "UPSTREAM_TECH", "本次生成未完成，稍后重试", true),

    UPSTREAM_SERVER_ERROR("PROVIDER", "UPSTREAM_TECH", "本次生成未完成，稍后重试", true),

    UPSTREAM_BAD_REQUEST("PROVIDER", "UPSTREAM_TECH", "本次生成未完成", false),

    UPSTREAM_QUERY_NOT_FOUND("PROVIDER", "UPSTREAM_TECH", "上游查询接口不存在或任务已失效，请联系管理员", false),

    MODEL_PARAMETER_INCOMPATIBLE("PROVIDER", "UPSTREAM_TECH", "当前生成设置不受支持，调整后重试", false),

    UPSTREAM_CONTENT_FILTERED("PROVIDER", "UPSTREAM_CONTENT", "提示词或参考图未通过审核，请修改后重试", false),

    REAL_PERSON_RESTRICTED("PROVIDER", "UPSTREAM_CONTENT", "参考图可能包含真人，更换后重试", false),

    RESULT_INVALID("PLATFORM", "RESULT", "生成结果不可用，重新生成", true),

    RESULT_FORMAT_INVALID("PLATFORM", "RESULT", "模型返回的内容格式不符合要求，请重新生成", true),

    OSS_PERSIST_FAILED("PLATFORM", "INTERNAL", "生成结果保存失败，重新生成", true),

    AI_GENERATION_FAILED("PLATFORM", "INTERNAL", "本次生成未完成，稍后重试", true),

    CALLBACK_FAILED("PLATFORM", "INTERNAL", "任务处理未完成，重新发起", true),

    PERSIST_FAILED("PLATFORM", "INTERNAL", "任务保存失败，重新提交", true),

    TASK_INTERRUPTED("PLATFORM", "INTERNAL", "任务已中断，重新发起", true),

    UNKNOWN("PLATFORM", "INTERNAL", "任务未完成，稍后再试", true);

    private final String errorSource;

    private final String errorType;

    private final String userMessage;

    private final boolean retryable;

    TaskErrorCode(String errorSource, String errorType, String userMessage, boolean retryable) {
        this.errorSource = errorSource;
        this.errorType = errorType;
        this.userMessage = userMessage;
        this.retryable = retryable;
    }

    public String getErrorSource() {
        return errorSource;
    }

    public String getErrorType() {
        return errorType;
    }

    public String getUserMessage() {
        return userMessage;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
