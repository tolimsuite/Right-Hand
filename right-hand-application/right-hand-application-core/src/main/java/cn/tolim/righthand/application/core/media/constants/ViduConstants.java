package cn.tolim.righthand.application.core.media.constants;

import java.util.Set;

public final class ViduConstants {

    private ViduConstants() {}

    public static final String AUTH_TOKEN_PREFIX = "Token ";
    public static final String HEADER_TOKEN = "Token";
    public static final int HTTP_TIMEOUT_MS = 120_000;

    public static final String PROTOCOL_IMAGE = "vidu-image";
    public static final String PROTOCOL_VIDEO = "vidu-video";

    public static final String PROVIDER_CODE = "vidu";

    public static final String DEFAULT_IMAGE_MODEL_CODE = "viduq2";

    public static final String TASK_STATUS_PROCESSING = "PROCESSING";
    public static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    public static final String TASK_STATUS_FAILED = "FAILED";

    public static final String JSON_MODEL = "model";
    public static final String JSON_PROMPT = "prompt";
    public static final String JSON_IMAGES = "images";
    public static final String JSON_ASPECT_RATIO = "aspect_ratio";
    public static final String JSON_DURATION = "duration";
    public static final String JSON_SUBJECTS = "subjects";
    public static final String JSON_VIDEOS = "videos";
    public static final String JSON_START_IMAGE = "start_image";
    public static final String JSON_IMAGE_SETTINGS = "image_settings";
    public static final String JSON_KEY_IMAGE = "key_image";
    public static final String JSON_SUBJECT_NAME = "name";
    public static final String JSON_AUTO_SUBJECTS = "auto_subjects";

    public static final Set<String> UPSTREAM_FIELD_WHITELIST = Set.of(
            "model",
            "prompt",
            "images",
            "videos",
            "subjects",
            "auto_subjects",
            "duration",
            "seed",
            "aspect_ratio",
            "resolution",
            "movement_amplitude",
            "style",
            "is_rec",
            "payload",
            "off_peak",
            "watermark",
            "wm_position",
            "wm_url",
            "meta_data",
            "start_image",
            "image_settings",
            "template",
            "area",
            "beast",
            "story",
            "video_url",
            "video_creation_id",
            "audio_url",
            "text",
            "speed",
            "volume",
            "ref_photo_url");

    public static final String OPTIONS_KEY_IMAGES = "images";
    public static final String OPTIONS_VIDU_SCENARIO = "viduScenario";
    public static final String OPTIONS_VIDU_ENDPOINT = "viduEndpoint";
    public static final String OPTIONS_SCENARIO = "scenario";
    public static final String OPTIONS_IMAGE_SETTINGS = "image_settings";
    public static final String OPTIONS_START_IMAGE = "start_image";
    public static final String OPTIONS_SUBJECTS = "subjects";
    public static final String OPTIONS_VIDEOS = "videos";
    public static final String OPTIONS_START_END = "start_end";
    public static final String OPTIONS_START_END_MODE = "start_end_mode";
    public static final String OPTIONS_END_IMAGE_URL_CAMEL = "endImageUrl";
    public static final String OPTIONS_END_IMAGE_URL_SNAKE = "end_image_url";
    public static final String OPTIONS_KEY_IMAGES_ALT = "key_images";
    public static final String OPTIONS_KEY_IMAGES_CAMEL = "keyImages";

    public static final String JSON_TASK_ID = "task_id";
    public static final String JSON_PATH_DATA_TASK_ID = "data.task_id";
    public static final String JSON_PATH_DATA_ID = "data.id";
    public static final String JSON_ID = "id";
    public static final String JSON_PATH_OUTPUT_TASK_ID = "output.task_id";

    public static final String JSON_PATH_DATA_CREATIONS_0_URL = "data.creations.0.url";
    public static final String JSON_PATH_CREATIONS_0_URL = "creations.0.url";
    public static final String JSON_IMAGE_URL = "image_url";
    public static final String JSON_PATH_DATA_IMAGE_URL = "data.image_url";
    public static final String JSON_URL = "url";
    public static final String JSON_PATH_DATA_URL = "data.url";
    public static final String JSON_PATH_OUTPUT_RESULTS_0_URL = "output.results.0.url";

    public static final String JSON_STATE = "state";
    public static final String JSON_STATUS = "status";
    public static final String JSON_PATH_DATA_STATE = "data.state";
    public static final String JSON_PATH_DATA_STATUS = "data.status";
    public static final String JSON_TASK_STATUS = "task_status";
    public static final String JSON_PATH_DATA_TASK_STATUS = "data.task_status";
    public static final String JSON_PATH_OUTPUT_TASK_STATUS = "output.task_status";

    public static final String JSON_VIDEO_URL = "video_url";
    public static final String JSON_PATH_DATA_VIDEO_URL = "data.video_url";
    public static final String JSON_PATH_OUTPUT_VIDEO_URL = "output.video_url";

    public static final String JSON_PATH_ERROR_MESSAGE = "error.message";
    public static final String JSON_PATH_ERROR_MSG = "error.msg";
    public static final String JSON_ERROR = "error";
    public static final String JSON_MESSAGE = "message";
    public static final String JSON_PATH_DATA_ERROR = "data.error";
    public static final String JSON_PATH_DATA_MESSAGE = "data.message";

    public static final String SIZE_DIMENSION_SPLIT_REGEX = "\\*";

    public static final String JSON_AUDIO = "audio";
    public static final String JSON_BGM = "bgm";
    public static final String JSON_AUDIO_TYPE = "audio_type";
    public static final String JSON_VOICE_ID = "voice_id";
    public static final String JSON_RESOLUTION = "resolution";
    public static final String JSON_SEED = "seed";
    public static final String JSON_MOVEMENT_AMPLITUDE = "movement_amplitude";
    public static final String JSON_STYLE = "style";
    public static final String JSON_CALLBACK_URL = "callback_url";

    public static final String JSON_AUDIO_URL = "audio_url";
    public static final String JSON_TEXT = "text";
    public static final String JSON_SPEED = "speed";
    public static final String JSON_REF_PHOTO_URL = "ref_photo_url";
    public static final String JSON_VOLUME = "volume";

    public static final String AUDIO_TYPE_ALL = "all";
    public static final String AUDIO_TYPE_SPEECH_ONLY = "speech_only";
    public static final String AUDIO_TYPE_SOUND_EFFECT_ONLY = "sound_effect_only";

    public static final Set<String> AUDIO_TYPE_ENUMS =
            Set.of(AUDIO_TYPE_ALL, AUDIO_TYPE_SPEECH_ONLY, AUDIO_TYPE_SOUND_EFFECT_ONLY);

    public static final String JSON_ERR_CODE = "err_code";
    public static final String JSON_PATH_DATA_ERR_CODE = "data.err_code";

    public static final String CALLBACK_ACCESS_KEY = "vidu";
    public static final String HDR_HMAC_SIGNED_HEADERS = "X-HMAC-SIGNED-HEADERS";
    public static final String HDR_HMAC_SIGNATURE = "X-HMAC-SIGNATURE";
    public static final String HDR_HMAC_ALGORITHM = "X-HMAC-ALGORITHM";
    public static final String HMAC_ALGORITHM_VALUE = "hmac-sha256";
    public static final String HDR_HMAC_ACCESS_KEY = "X-HMAC-ACCESS-KEY";
    public static final String HDR_REQUEST_NONCE = "x-request-nonce";

    public static final String OPTIONS_RESOLUTION = "resolution";
    public static final String OPTIONS_SEED = "seed";
    public static final String OPTIONS_MOVEMENT_AMPLITUDE = "movement_amplitude";

    public static final String OPTIONS_VIDEO_URL = "video_url";
    public static final String OPTIONS_AUDIO_URL = "audio_url";
    public static final String OPTIONS_SPEED = "speed";
    public static final String OPTIONS_REF_PHOTO_URL = "ref_photo_url";
    public static final String OPTIONS_VOLUME = "volume";
    public static final String OPTIONS_VOICE_ID = "voice_id";

    public static final String STRATEGY_KEY_CALLBACK_BASE_URL = "callbackBaseUrl";
}
