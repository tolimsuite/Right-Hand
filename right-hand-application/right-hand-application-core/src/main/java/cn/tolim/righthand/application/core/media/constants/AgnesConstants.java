package cn.tolim.righthand.application.core.media.constants;

import java.util.Set;

public final class AgnesConstants {

    private AgnesConstants() {}

    public static final String PROVIDER_CODE = "agnes";

    public static final String PROTOCOL_IMAGE = "agnes-image";

    public static final String PROTOCOL_VIDEO = "agnes-video";
    public static final String DEFAULT_IMAGE_MODEL = "agnes-image-2.1-flash";

    public static final String IMAGE_MODEL_20_FLASH = "agnes-image-2.0-flash";

    public static final String IMAGE_MODEL_21_FLASH = "agnes-image-2.1-flash";

    public static final String DEFAULT_VIDEO_MODEL = "agnes-video-v2.0";
    public static final String VIDEO_MODEL_25 = "agnes-video-2.5";
    public static final String VIDEO_MODEL_25_FLASH = "agnes-video-2.5-flash";
    public static final int VIDEO_25_MIN_SECONDS = 4;
    public static final int VIDEO_25_MAX_SECONDS = 12;
    public static final int VIDEO_25_DEFAULT_SECONDS = 5;
    public static final int VIDEO_25_FLASH_MAX_IMAGES = 5;
    public static final String JSON_MODEL = "model";
    public static final String JSON_PROMPT = "prompt";
    public static final String JSON_SIZE = "size";
    public static final String JSON_RATIO = "ratio";
    public static final String JSON_IMAGE = "image";
    public static final String JSON_EXTRA_BODY = "extra_body";
    public static final String JSON_RESPONSE_FORMAT = "response_format";
    public static final String JSON_MODE = "mode";

    public static final String MODE_KEYFRAMES = "keyframes";
    public static final String JSON_RETURN_BASE64 = "return_base64";

    public static final String DEFAULT_IMAGE_SIZE = "1024x1024";

    public static final String SIZE_TIER_1K = "1K";

    public static final Set<String> SIZE_TIERS = Set.of("1K", "2K", "3K", "4K");

    public static final Set<String> IMAGE_20_SIZES = Set.of("1024x768", "1024x1024", "768x1024");

    public static final Set<String> SUPPORTED_RATIOS =
            Set.of("1:1", "3:4", "4:3", "16:9", "9:16", "2:3", "3:2", "21:9");

    public static final String RESPONSE_FORMAT_B64 = "b64_json";

    public static final String RESPONSE_FORMAT_URL = "url";
    public static final String JSON_WIDTH = "width";
    public static final String JSON_HEIGHT = "height";
    public static final String JSON_NUM_FRAMES = "num_frames";
    public static final String JSON_FRAME_RATE = "frame_rate";
    public static final String JSON_NEGATIVE_PROMPT = "negative_prompt";

    public static final int DEFAULT_VIDEO_WIDTH = 1152;
    public static final int DEFAULT_VIDEO_HEIGHT = 768;
    public static final int DEFAULT_FRAME_RATE = 24;
    public static final int DEFAULT_NUM_FRAMES = 121;
    public static final int MAX_NUM_FRAMES = 441;
    public static final int MIN_NUM_FRAMES = 81;
    public static final String STATUS_QUEUED = "queued";
    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_IN_PROGRESS = "in_progress";
    public static final String STATUS_COMPLETED = "completed";
    public static final String STATUS_FAILED = "failed";

    public static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    public static final String TASK_STATUS_FAILED = "FAILED";
    public static final String TASK_STATUS_PROCESSING = "PROCESSING";
    public static final String ERROR_API_KEY_EMPTY = "密钥未配置";
    public static final String ERROR_BASE_URL_EMPTY = "网关未配置";
    public static final String ERROR_API_SUFFIX_EMPTY = "路径未配置";
    public static final String ERROR_NO_IMAGE = "出图失败";

    public static final String ERROR_SIZE_UNSUPPORTED = "图片尺寸不支持";

    public static final String ERROR_RATIO_UNSUPPORTED = "图片比例不支持";

    public static final String ERROR_RATIO_DISABLED = "该模型不支持比例";

    public static final String ERROR_SIZE_RATIO_CONFLICT = "尺寸比例不能同传";
    public static final String IMAGE_SUFFIX_PNG = ".png";
    public static final String IMAGE_CONTENT_TYPE_PNG = "image/png";
    public static final int LOG_RESPONSE_SNIPPET_MAX = 500;
}
