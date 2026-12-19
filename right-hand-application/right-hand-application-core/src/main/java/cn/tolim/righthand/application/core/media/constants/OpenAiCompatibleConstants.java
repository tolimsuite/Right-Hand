package cn.tolim.righthand.application.core.media.constants;

public final class OpenAiCompatibleConstants {

    private OpenAiCompatibleConstants() {}

    public static final String PROTOCOL_TEXT = "openai-compatible-text";

    public static final String DEFAULT_TEXT_MODEL = "gpt-4o-mini";

    public static final String ERROR_API_KEY_EMPTY = "模型密钥未配置";

    public static final String ERROR_BASE_URL_EMPTY = "模型网关未配置";

    public static final String ERROR_API_SUFFIX_EMPTY = "模型路径未配置";
}
