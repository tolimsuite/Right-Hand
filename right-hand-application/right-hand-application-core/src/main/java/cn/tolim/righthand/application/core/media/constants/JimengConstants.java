package cn.tolim.righthand.application.core.media.constants;

import java.util.Map;

public final class JimengConstants {

    private JimengConstants() {}

    public static final String PROTOCOL_IMAGE = "jimeng-image";

    public static final String PROTOCOL_VIDEO = "jimeng-video";

    public static final String PROVIDER_CODE = "jimeng";

    public static final String MODEL_CODE_V31 = "jimeng-image-3.1";
    public static final String MODEL_CODE_V40 = "jimeng-image-4.0";
    public static final String MODEL_CODE_V46 = "jimeng-image-4.6";
    public static final String MODEL_CODE_ULTRA = "jimeng-image-ultra";

    public static final String REQ_KEY_V31 = "jimeng_t2i_v31";
    public static final String REQ_KEY_V40 = "jimeng_t2i_v40";
    public static final String REQ_KEY_V46 = "jimeng_seedream46_cvtob";
    public static final String REQ_KEY_ULTRA = "jimeng_i2i_seed3_tilesr_cvtob";

    public static final Map<String, String> MODEL_CODE_TO_REQ_KEY = Map.of(
            MODEL_CODE_V31, REQ_KEY_V31,
            MODEL_CODE_V40, REQ_KEY_V40,
            MODEL_CODE_V46, REQ_KEY_V46,
            MODEL_CODE_ULTRA, REQ_KEY_ULTRA);

    public static final String VIDEO_MODEL_CODE_V30_PRO = "jimeng-video-3.0-pro";
    public static final String VIDEO_MODEL_CODE_V30 = "jimeng-video-3.0";

    public static final String VIDEO_REQ_KEY_V30_PRO = "jimeng_ti2v_v30_pro";

    public static final String VIDEO_REQ_KEY_V30_T2V_720 = "jimeng_t2v_v30";
    public static final String VIDEO_REQ_KEY_V30_I2V_FIRST_720 = "jimeng_i2v_first_v30";
    public static final String VIDEO_REQ_KEY_V30_I2V_FIRST_TAIL_720 = "jimeng_i2v_first_tail_v30";
    public static final String VIDEO_REQ_KEY_V30_T2V_1080 = "jimeng_t2v_v30_1080p";
    public static final String VIDEO_REQ_KEY_V30_I2V_FIRST_1080 = "jimeng_i2v_first_v30_1080";
    public static final String VIDEO_REQ_KEY_V30_I2V_FIRST_TAIL_1080 = "jimeng_i2v_first_tail_v30_1080";

    public static final Map<String, String> VIDEO_MODEL_CODE_TO_REQ_KEY = Map.of(
            VIDEO_MODEL_CODE_V30_PRO, VIDEO_REQ_KEY_V30_PRO,
            VIDEO_MODEL_CODE_V30, VIDEO_REQ_KEY_V30_T2V_720);

    public static final String VIDEO_TASK_ID_REQ_KEY_SEPARATOR = "|";

    public static final String VIDEO_RESOLUTION_1080P = "1080P";
    public static final String VIDEO_RESOLUTION_720P = "720P";

    public static final String JSON_FRAMES = "frames";
    public static final String JSON_ASPECT_RATIO = "aspect_ratio";
    public static final String RESP_VIDEO_URL = "video_url";

    public static final int VIDEO_FRAMES_PER_SECOND_FACTOR = 24;
    public static final int VIDEO_DURATION_SHORT_SECONDS = 5;
    public static final int VIDEO_DURATION_LONG_SECONDS = 10;
    public static final int VIDEO_DURATION_SNAP_THRESHOLD_SECONDS = 7;
    public static final int VIDEO_DEFAULT_DURATION_SECONDS = 5;
    public static final String VIDEO_DEFAULT_ASPECT_RATIO = "16:9";
    public static final int VIDEO_PROMPT_MAX_LENGTH = 800;

    public static final int MAX_REF_IMAGES_V31 = 0;
    public static final int MAX_REF_IMAGES_V40 = 10;
    public static final int MAX_REF_IMAGES_V46 = 14;
    public static final int MIN_REF_IMAGES_ULTRA = 1;
    public static final int MAX_REF_IMAGES_ULTRA = 1;

    public static final String REGION = "cn-north-1";
    public static final String SERVICE = "cv";
    public static final String SIGN_ALGORITHM = "HMAC-SHA256";
    public static final String SIGN_REQUEST_SUFFIX = "request";
    public static final int HTTP_TIMEOUT_MS = 120_000;

    public static final String QUERY_ACTION = "Action";
    public static final String QUERY_VERSION = "Version";
    public static final String API_VERSION = "2022-08-31";
    public static final String ACTION_SUBMIT = "CVSync2AsyncSubmitTask";
    public static final String ACTION_QUERY = "CVSync2AsyncGetResult";

    public static final String HEADER_HOST = "Host";
    public static final String HEADER_X_DATE = "X-Date";
    public static final String HEADER_X_CONTENT_SHA256 = "X-Content-Sha256";
    public static final String HEADER_AUTHORIZATION = "Authorization";
    public static final String HEADER_CONTENT_TYPE = "Content-Type";
    public static final String CONTENT_TYPE_JSON = "application/json";

    public static final String JSON_REQ_KEY = "req_key";
    public static final String JSON_PROMPT = "prompt";
    public static final String JSON_IMAGE_URLS = "image_urls";
    public static final String JSON_BINARY_DATA_BASE64 = "binary_data_base64";
    public static final String JSON_TASK_ID = "task_id";
    public static final String JSON_REQ_JSON = "req_json";
    public static final String JSON_WIDTH = "width";
    public static final String JSON_HEIGHT = "height";
    public static final String JSON_SIZE = "size";
    public static final String JSON_SCALE = "scale";
    public static final String JSON_FORCE_SINGLE = "force_single";
    public static final String JSON_MIN_RATIO = "min_ratio";
    public static final String JSON_MAX_RATIO = "max_ratio";
    public static final String JSON_USE_PRE_LLM = "use_pre_llm";
    public static final String JSON_SEED = "seed";
    public static final String JSON_RESOLUTION = "resolution";
    public static final String JSON_RETURN_URL = "return_url";
    public static final String DEFAULT_RETURN_URL_JSON = "{\"return_url\":true}";

    public static final String RESP_CODE = "code";
    public static final String RESP_DATA = "data";
    public static final String RESP_MESSAGE = "message";
    public static final String RESP_TASK_ID = "task_id";
    public static final String RESP_STATUS = "status";
    public static final String RESP_IMAGE_URLS = "image_urls";
    public static final int RESP_CODE_SUCCESS = 10000;
    public static final String RESP_REQUEST_ID = "request_id";

    public static final String VENDOR_STATUS_IN_QUEUE = "in_queue";
    public static final String VENDOR_STATUS_GENERATING = "generating";
    public static final String VENDOR_STATUS_DONE = "done";
    public static final String VENDOR_STATUS_NOT_FOUND = "not_found";
    public static final String VENDOR_STATUS_EXPIRED = "expired";

    public static final String TASK_STATUS_PROCESSING = "PROCESSING";
    public static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    public static final String TASK_STATUS_FAILED = "FAILED";

    public static final String OPTIONS_WIDTH = "width";
    public static final String OPTIONS_HEIGHT = "height";
    public static final String OPTIONS_SCALE = "scale";
    public static final String OPTIONS_FORCE_SINGLE = "force_single";
    public static final String OPTIONS_MIN_RATIO = "min_ratio";
    public static final String OPTIONS_MAX_RATIO = "max_ratio";
    public static final String OPTIONS_USE_PRE_LLM = "use_pre_llm";
    public static final String OPTIONS_SEED = "seed";
    public static final String OPTIONS_RESOLUTION = "resolution";
    public static final String OPTIONS_IMAGES = "images";
    public static final String OPTIONS_REFERENCE_IMAGES = "referenceImages";

    public static final String SIZE_DIMENSION_SPLIT_REGEX = "[xX×*]";

    public static final int PROMPT_MAX_LENGTH = 800;

    public static final int SIZE_AREA_1K = 1024 * 1024;
    public static final int SIZE_AREA_2K = 2048 * 2048;
    public static final int SIZE_AREA_4K = 4096 * 4096;

    public static final double SCALE_V40_MIN = 0.0;
    public static final double SCALE_V40_MAX = 1.0;
    public static final double SCALE_V40_DEFAULT = 0.5;
    public static final int SCALE_V46_MIN = 1;
    public static final int SCALE_V46_MAX = 100;
    public static final int SCALE_V46_DEFAULT = 50;
    public static final int SCALE_ULTRA_MIN = 0;
    public static final int SCALE_ULTRA_MAX = 100;

    public static final String ULTRA_RESOLUTION_4K = "4k";
    public static final String ULTRA_RESOLUTION_8K = "8k";

    public static final int LOG_PROMPT_ABBREV_MAX = 200;
    public static final int LOG_RESPONSE_SNIPPET_MAX = 500;
}
