package cn.tolim.righthand.application.core.media.constants;

public final class ViduAudioConstants {

    private ViduAudioConstants() {}

    public static final String PATH_AUDIO_TTS = "/ent/v2/audio-tts";
    public static final String PATH_TEXT2AUDIO = "/ent/v2/text2audio";
    public static final String PATH_TIMING2AUDIO = "/ent/v2/timing2audio";
    public static final String PATH_LIP_SYNC = "/ent/v2/lip-sync";

    public static final String TTS_TEXT = "text";
    public static final String TTS_VOICE_SETTING_VOICE_ID = "voice_setting_voice_id";
    public static final String TTS_VOICE_SETTING_SPEED = "voice_setting_speed";
    public static final String TTS_VOICE_SETTING_VOLUME = "voice_setting_volume";
    public static final String TTS_VOICE_SETTING_PITCH = "voice_setting_pitch";
    public static final String TTS_VOICE_SETTING_EMOTION = "voice_setting_emotion";
    public static final String TTS_PRONUNCIATION_DICT_TONE = "pronunciation_dict_tone";
    public static final String TTS_PAYLOAD = "payload";

    public static final String TEXT2AUDIO_MODEL = "model";
    public static final String TEXT2AUDIO_PROMPT = "prompt";
    public static final String TEXT2AUDIO_DURATION = "duration";
    public static final String TEXT2AUDIO_SEED = "seed";

    public static final String TIMING2AUDIO_TIMING_PROMPTS = "timing_prompts";
    public static final String TIMING2AUDIO_FROM = "from";
    public static final String TIMING2AUDIO_TO = "to";
    public static final String TIMING2AUDIO_PROMPT = "prompt";

    public static final String LIP_SYNC_VIDEO_URL = "video_url";
    public static final String LIP_SYNC_AUDIO_URL = "audio_url";
    public static final String LIP_SYNC_TEXT = "text";
    public static final String LIP_SYNC_SPEED = "speed";
    public static final String LIP_SYNC_VOICE_ID = "voice_id";
    public static final String LIP_SYNC_REF_PHOTO_URL = "ref_photo_url";
    public static final String LIP_SYNC_VOLUME = "volume";
}
