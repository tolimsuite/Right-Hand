package cn.tolim.righthand.application.core.media.constants;

public final class VolcengineTtsConstants {

    private VolcengineTtsConstants() {}

    public static final String PROTOCOL_TTS = "volcengine-tts";

    public static final String MODEL_HINT_SEED_TTS = "seed-tts";
    public static final String MODEL_HINT_SEED_ICL = "seed-icl";

    public static final String DEFAULT_MODEL = "seed-tts-2.0";

    public static final int HTTP_TIMEOUT_MS = 30_000;

    public static final int STREAM_HTTP_TIMEOUT_MS = 120_000;

    public static final String HEADER_API_KEY = "X-Api-Key";
    public static final String HEADER_RESOURCE_ID = "X-Api-Resource-Id";
    public static final String HEADER_REQUEST_ID = "X-Api-Request-Id";

    public static final String RESOURCE_ID_SEED_TTS_1_0 = "seed-tts-1.0";
    public static final String RESOURCE_ID_SEED_TTS_2_0 = "seed-tts-2.0";
    public static final String RESOURCE_ID_SEED_ICL_1_0 = "seed-icl-1.0";
    public static final String RESOURCE_ID_SEED_ICL_2_0 = "seed-icl-2.0";

    public static final String DEFAULT_AUDIO_FORMAT = "mp3";
    public static final int DEFAULT_SAMPLE_RATE = 24000;
    public static final int DEFAULT_EMOTION_SCALE = 4;

    public static final String AUDIO_FORMAT_WAV = "wav";

    public static final String AUDIO_FORMAT_PCM = "pcm";

    public static final int PCM_BITS_PER_SAMPLE = 16;

    public static final int PCM_CHANNELS = 1;

    public static final int EMOTION_SCALE_MIN = 1;

    public static final int EMOTION_SCALE_MAX = 5;

    public static final int SPEECH_RATE_MIN = -50;
    public static final int SPEECH_RATE_MAX = 100;
    public static final int LOUDNESS_RATE_MIN = -50;
    public static final int LOUDNESS_RATE_MAX = 100;
    public static final int PITCH_MIN = -12;
    public static final int PITCH_MAX = 12;
    public static final int SILENCE_DURATION_MAX = 30_000;

    public static final String RESP_CODE = "code";
    public static final String RESP_MESSAGE = "message";
    public static final String RESP_TASK_ID = "data.task_id";
    public static final String RESP_TASK_STATUS = "data.task_status";
    public static final String RESP_AUDIO_URL = "data.audio_url";

    public static final String RESP_DATA = "data";

    public static final int STREAM_CODE_CHUNK = 0;
    public static final int STREAM_CODE_END = 20_000_000;

    public static final String AUDIO_SUFFIX_MP3 = ".mp3";
    public static final String AUDIO_SUFFIX_WAV = ".wav";
    public static final String AUDIO_SUFFIX_OGG = ".ogg";
    public static final String AUDIO_SUFFIX_PCM = ".pcm";
    public static final String AUDIO_CONTENT_TYPE_MP3 = "audio/mpeg";
    public static final String AUDIO_CONTENT_TYPE_WAV = "audio/wav";
    public static final String AUDIO_CONTENT_TYPE_OGG = "audio/ogg";
    public static final String AUDIO_CONTENT_TYPE_PCM = "audio/L16";

    public static final int VENDOR_TASK_STATUS_RUNNING = 1;
    public static final int VENDOR_TASK_STATUS_SUCCESS = 2;
    public static final int VENDOR_TASK_STATUS_FAILURE = 3;

    public static final int VENDOR_CODE_OK = 20_000_000;

    public static final String TASK_STATUS_PROCESSING = "PROCESSING";
    public static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    public static final String TASK_STATUS_FAILED = "FAILED";

    public static final String FIELD_USER = "user";
    public static final String FIELD_USER_UID = "uid";
    public static final String FIELD_UNIQUE_ID = "unique_id";
    public static final String FIELD_NAMESPACE = "namespace";
    public static final String FIELD_REQ_PARAMS = "req_params";
    public static final String FIELD_TEXT = "text";
    public static final String FIELD_SSML = "ssml";
    public static final String FIELD_MODEL = "model";
    public static final String FIELD_SPEAKER = "speaker";
    public static final String FIELD_AUDIO_PARAMS = "audio_params";
    public static final String FIELD_FORMAT = "format";
    public static final String FIELD_SAMPLE_RATE = "sample_rate";
    public static final String FIELD_EMOTION = "emotion";
    public static final String FIELD_EMOTION_SCALE = "emotion_scale";
    public static final String FIELD_SPEECH_RATE = "speech_rate";
    public static final String FIELD_LOUDNESS_RATE = "loudness_rate";
    public static final String FIELD_ENABLE_TIMESTAMP = "enable_timestamp";
    public static final String FIELD_ENABLE_SUBTITLE = "enable_subtitle";
    public static final String FIELD_ADDITIONS = "additions";
    public static final String FIELD_ADDITIONS_SILENCE_DURATION = "silence_duration";
    public static final String FIELD_ADDITIONS_POST_PROCESS = "post_process";
    public static final String FIELD_ADDITIONS_POST_PROCESS_PITCH = "pitch";
    public static final String FIELD_CONTEXT_TEXTS = "context_texts";
    public static final String FIELD_TASK_ID = "task_id";

    public static final String EMOTION_INSTRUCTION_TEMPLATE = "请用%s的情感语气朗读这段话";

    public static final String NAMESPACE_DEFAULT = "BidirectionalTTS";

    public static final String CAPABILITY_KEY_RESOURCE_ID = "resourceId";
    public static final String CAPABILITY_KEY_DEFAULT_SUB_MODEL = "defaultSubModel";

    public static final String OPTIONS_SSML = "ssml";
    public static final String OPTIONS_SILENCE_DURATION_MS = "silenceDurationMs";
    public static final String OPTIONS_SUB_MODEL = "subModel";

    public static final int LOG_TEXT_ABBREV_MAX = 80;

    public static final String ERR_APP_ID_EMPTY = "鉴权缺失";
    public static final String ERR_VOICE_EMPTY = "音色无效";
    public static final String ERR_TEXT_EMPTY = "文本为空";
    public static final String ERR_TTS_SUBMIT = "配音失败";
    public static final String ERR_TTS_QUERY = "查询失败";
    public static final String ERR_TTS_STREAM = "合成失败";
    public static final String ERR_TTS_NO_AUDIO = "合成为空";
}
