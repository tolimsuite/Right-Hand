package cn.tolim.righthand.application.core.media.constants;

public final class OpenAiImageConstants {

    private OpenAiImageConstants() {}

    public static final String PROVIDER_CODE = "openai";

    public static final String PROTOCOL_IMAGE = "openai-image";

    public static final String DEFAULT_IMAGE_MODEL = "gpt-image-2";
    public static final String JSON_MODEL = "model";
    public static final String JSON_PROMPT = "prompt";
    public static final String JSON_N = "n";
    public static final String JSON_SIZE = "size";
    public static final String JSON_QUALITY = "quality";
    public static final String JSON_BACKGROUND = "background";
    public static final String JSON_OUTPUT_FORMAT = "output_format";
    public static final String JSON_OUTPUT_COMPRESSION = "output_compression";
    public static final String JSON_MODERATION = "moderation";
    public static final String JSON_IMAGES = "images";
    public static final String JSON_IMAGE_URL = "image_url";
    public static final String JSON_DATA = "data";
    public static final String JSON_B64 = "b64_json";
    public static final String JSON_URL = "url";
    public static final String JSON_ERROR = "error";
    public static final String JSON_MESSAGE = "message";
    public static final int MAX_REFERENCE_IMAGES = 16;

    public static final String DEFAULT_IMAGE_SIZE = "1024x1024";

    public static final int MAX_IMAGE_COUNT = 10;

    public static final int IMAGE_TIMEOUT_MS = 300_000;
    public static final String IMAGE_SUFFIX_PNG = ".png";
    public static final String IMAGE_CONTENT_TYPE_PNG = "image/png";
    public static final String IMAGE_SUFFIX_JPG = ".jpg";
    public static final String IMAGE_CONTENT_TYPE_JPEG = "image/jpeg";
    public static final String IMAGE_SUFFIX_WEBP = ".webp";
    public static final String IMAGE_CONTENT_TYPE_WEBP = "image/webp";
    public static final String OUTPUT_FORMAT_PNG = "png";
    public static final String OUTPUT_FORMAT_JPEG = "jpeg";
    public static final String OUTPUT_FORMAT_JPG = "jpg";
    public static final String OUTPUT_FORMAT_WEBP = "webp";
    public static final int LOG_RESPONSE_SNIPPET_MAX = 500;
    public static final String ERROR_API_KEY_EMPTY = "密钥未配置";
    public static final String ERROR_BASE_URL_EMPTY = "网关未配置";
    public static final String ERROR_NO_IMAGE = "出图失败";
    public static final String ERROR_SERIALIZE = "序列化失败";

    public static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
}
