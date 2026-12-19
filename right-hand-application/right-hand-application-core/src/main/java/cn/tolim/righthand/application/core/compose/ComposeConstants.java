package cn.tolim.righthand.application.core.compose;

import cn.hutool.core.util.StrUtil;
import java.util.Set;

public final class ComposeConstants {

    private ComposeConstants() {}

    public static final int TIMELINE_VERSION = 1;

    public static final Set<String> VALID_RESOLUTIONS = Set.of("SD", "HD", "FHD", "2K", "4K");

    public static boolean isValidResolution(String resolution) {
        return StrUtil.isBlank(resolution)
                || VALID_RESOLUTIONS.contains(resolution.trim().toUpperCase());
    }

    public static final String MEDIA_TYPE_COMPOSE = "COMPOSE";

    public static final String PROTOCOL_MPS = "tencent-mps";

    public static final String CALLBACK_GEN_RECORD = "gen_record";

    public static final String CALLBACK_EPISODE_EDITOR = "episode_editor";

    public static final String GEN_TYPE_COMPOSE = "compose";

    public static final int EXPORT_STATUS_COMPOSING = 1;

    public static final int EXPORT_STATUS_SUCCESS = 2;

    public static final int EXPORT_STATUS_FAILED = 3;

    public static final int GEN_STATUS_SUCCESS = 1;

    public static final String BIZ_TASK_TYPE_AUDIO_RECORD = "audio_record";

    public static final String ALIGN_STRATEGY_AUDIO = "AUDIO";

    public static final String MATERIAL_LABEL_VIDEO = "视频素材";

    public static final String MATERIAL_LABEL_AUDIO = "配音素材";

    public static final String MATERIAL_LABEL_BGM = "背景音乐";
}
