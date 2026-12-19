package cn.tolim.righthand.application.core.media.constants;

public final class DashscopeConstants {

    private DashscopeConstants() {}

    public static final String PROTOCOL_IMAGE = "dashscope-image";
    public static final String PROTOCOL_VIDEO = "dashscope-video";

    public static final String PROVIDER_CODE = "dashscope";
    public static final String PROVIDER_CODE_WAN3 = "dashscope-wan3";

    public static final String URL_TASK_ID_PLACEHOLDER = "{taskId}";

    public static final int HTTP_TIMEOUT_MS = 120_000;

    public static final String HEADER_ASYNC = "X-DashScope-Async";
    public static final String HEADER_ASYNC_ENABLE = "enable";

    public static final String HEADER_AUTHORIZATION = "Authorization";
    public static final String HEADER_CONTENT_TYPE = "Content-Type";
    public static final String AUTH_BEARER_PREFIX = "Bearer ";
    public static final String CONTENT_TYPE_JSON = "application/json";

    public static final String QWEN_IMAGE_DEFAULT_SIZE = "1664*928";

    public static final String MODEL_QWEN_IMAGE = "qwen-image";
    public static final String MODEL_QWEN_IMAGE_PLUS = "qwen-image-plus";
    public static final String MODEL_QWEN_IMAGE_MAX_PREFIX = "qwen-image-max";
    public static final String MODEL_QWEN_IMAGE_2_0_PREFIX = "qwen-image-2.0";
    public static final String MODEL_QWEN_IMAGE_2 = "qwen-image-2";

    public static final String MODEL_WAN_26_PREFIX = "wan2.6";
    public static final String MODEL_WAN_27_PREFIX = "wan2.7";
    public static final String MODEL_WAN_26_IMAGE_PREFIX = "wan2.6-image";
    public static final String MODEL_WAN_27_PRO_PREFIX = "wan2.7-image-pro";
    public static final String MODEL_WAN_2_DOT_PREFIX = "wan2.";
    public static final String MODEL_WANX_2_PREFIX = "wanx2.";
    public static final String MODEL_WANX_IMAGE_EDIT = "wanx2.1-imageedit";
    public static final String MODEL_KLING_PREFIX = "kling/";
    public static final String MODEL_PIXVERSE_PREFIX = "pixverse/";
    public static final String MODEL_LEGACY_WANX_KF2V_PREFIX = "wanx2.1-kf2v";
    public static final String MODEL_VIDEO_WAN_PREFIX = "wan";
    public static final String MODEL_VIDEO_WANX_PREFIX = "wanx";
    public static final String MODEL_WAN3 = "wan3.0-video";
    public static final String MODEL_WAN3_PRIME = "wan3.0-video-prime";
    public static final String MODEL_WAN3_PREFIX = "wan3.0-video";

    public static final int WAN3_MAX_REFERENCE_IMAGES = 10;
    public static final int WAN3_MAX_REFERENCE_VIDEOS = 5;
    public static final int WAN3_MAX_REFERENCE_AUDIOS = 5;
    public static final int WAN3_MAX_INPUT_VIDEO_SECONDS = 15;
    public static final int WAN3_MAX_INPUT_AUDIO_SECONDS = 15;
    public static final int WAN3_MIN_MEDIA_SECONDS = 1;
    public static final int WAN3_MAX_OUTPUT_SECONDS = 30;
    public static final int WAN3_MIN_OUTPUT_SECONDS = 2;

    public static final String TASK_STATUS_PROCESSING = "PROCESSING";
    public static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    public static final String TASK_STATUS_FAILED = "FAILED";

    public static final String JSON_MODEL = "model";
    public static final String JSON_INPUT = "input";
    public static final String JSON_PROMPT = "prompt";
    public static final String JSON_MESSAGES = "messages";
    public static final String JSON_ROLE = "role";
    public static final String JSON_ROLE_USER = "user";
    public static final String JSON_CONTENT = "content";
    public static final String JSON_TEXT = "text";
    public static final String JSON_IMAGE = "image";
    public static final String JSON_PARAMETERS = "parameters";
    public static final String JSON_NEGATIVE_PROMPT = "negative_prompt";
    public static final String JSON_N = "n";
    public static final String JSON_PROMPT_EXTEND = "prompt_extend";
    public static final String JSON_THINKING_MODE = "thinking_mode";
    public static final String JSON_ENABLE_SEQUENTIAL = "enable_sequential";
    public static final String JSON_ENABLE_INTERLEAVE = "enable_interleave";
    public static final int WAN_NEW_MAX_OUTPUT_N = 4;
    public static final String JSON_WATERMARK = "watermark";
    public static final String JSON_SIZE = "size";
    public static final String JSON_FIRST_FRAME_URL = "first_frame_url";
    public static final String JSON_LAST_FRAME_URL = "last_frame_url";
    public static final String MODEL_KF2V_KEYWORD = "kf2v";
    public static final int KF2V_FIXED_DURATION_SECONDS = 5;
    public static final String JSON_MEDIA = "media";
    public static final String JSON_IMG_URL = "img_url";
    public static final String JSON_DURATION = "duration";
    public static final String JSON_RESOLUTION = "resolution";
    public static final String JSON_TYPE = "type";
    public static final String JSON_URL = "url";
    public static final String MEDIA_ITEM_TYPE_IMAGE_URL = "image_url";
    public static final String DEFAULT_VIDEO_RESOLUTION = "720P";
    public static final String MODEL_HAPPYHORSE_PREFIX = "happyhorse";
    public static final String MEDIA_ITEM_TYPE_REFERENCE_IMAGE = "reference_image";
    public static final String JSON_RATIO = "ratio";
    public static final int HAPPYHORSE_MAX_REFERENCE_IMAGES = 9;
    public static final String HAPPYHORSE_DEFAULT_RATIO = "16:9";
    public static final int HAPPYHORSE_DURATION_MIN = 3;
    public static final int HAPPYHORSE_DURATION_MAX = 15;
    public static final int HAPPYHORSE_DEFAULT_DURATION = 5;
    public static final String RESOLUTION_1080P = "1080P";
    public static final java.util.Set<String> HAPPYHORSE_RATIOS =
            java.util.Set.of("16:9", "9:16", "3:4", "4:3", "4:5", "5:4", "1:1", "9:21", "21:9");
    public static final String JSON_KEY_CODE = "code";
    public static final String JSON_KEY_MESSAGE = "message";
    public static final String JSON_PATH_OUTPUT_CODE = "output.code";
    public static final String JSON_PATH_OUTPUT_MESSAGE = "output.message";

    public static final String OPTIONS_KEY_PARAMETERS = "parameters";
    public static final String OPTIONS_KEY_INPUT = "input";

    public static final String DEFAULT_IMAGE_SIZE = "1024*1024";
    public static final String DEFAULT_NEGATIVE_PROMPT = " ";
    public static final int DEFAULT_N = 1;
    public static final boolean DEFAULT_PROMPT_EXTEND = true;
    public static final boolean DEFAULT_WATERMARK = false;
}
