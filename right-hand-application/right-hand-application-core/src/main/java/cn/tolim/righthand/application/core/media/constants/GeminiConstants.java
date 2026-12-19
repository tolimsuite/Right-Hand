package cn.tolim.righthand.application.core.media.constants;

public final class GeminiConstants {

    private GeminiConstants() {}

    public static final String PROTOCOL_TEXT = "gemini-text";

    public static final String DEFAULT_THINKING_LEVEL = "low";

    public static final String DEFAULT_TEXT_MODEL = "gemini-3.1-pro-preview";
    public static final String PROTOCOL_IMAGE = "gemini-image";

    public static final String PROVIDER_CODE = "gemini";

    public static final String MODEL_FLASH_IMAGE = "gemini-3.1-flash-image-preview";

    public static final String MODEL_PRO_IMAGE = "gemini-3-pro-image-preview";
    public static final String MODEL_HINT_GEMINI = "gemini";

    public static final String HEADER_API_KEY = "x-goog-api-key";

    public static final String OPERATION_GENERATE_CONTENT = ":generateContent";

    public static final String ERROR_API_KEY_EMPTY = "Gemini apiKey 为空";
    public static final String DEFAULT_ASPECT_RATIO = "1:1";

    public static final int IMAGE_HTTP_TIMEOUT_MINUTES = 5;

    public static final String IMAGE_SUFFIX_PNG = ".png";

    public static final String IMAGE_CONTENT_TYPE_PNG = "image/png";

    public static final int LOG_RESPONSE_SNIPPET_MAX = 500;
}
