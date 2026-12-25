package cn.tolim.righthand.application.core.prompt.constant;

import cn.tolim.righthand.application.core.enums.AspectRatioEnum;
import cn.tolim.righthand.application.core.enums.AssetSourceTypeEnum;
import cn.tolim.righthand.application.core.enums.AssetTypeEnum;
import cn.tolim.righthand.application.core.enums.AudioSourceEnum;
import cn.tolim.righthand.application.core.enums.CommonEnableStatusEnum;
import cn.tolim.righthand.application.core.enums.CommonYesNoEnum;
import cn.tolim.righthand.application.core.enums.CreationModeEnum;
import cn.tolim.righthand.application.core.enums.CreationStepEnum;
import cn.tolim.righthand.application.core.enums.DirectorRecordingResolutionEnum;
import cn.tolim.righthand.application.core.enums.EpisodeStatusEnum;
import cn.tolim.righthand.application.core.enums.GenModeEnum;
import cn.tolim.righthand.application.core.enums.GenResultTargetEnum;
import cn.tolim.righthand.application.core.enums.GenTypeEnum;
import cn.tolim.righthand.application.core.enums.GenerateModeEnum;
import cn.tolim.righthand.application.core.enums.MediaTypeEnum;
import cn.tolim.righthand.application.core.enums.ModelTypeEnum;
import cn.tolim.righthand.application.core.enums.ProductTypeEnum;
import cn.tolim.righthand.application.core.enums.ProjectStatusEnum;
import cn.tolim.righthand.application.core.enums.ProjectTypeEnum;
import cn.tolim.righthand.application.core.enums.PromptTypeEnum;
import cn.tolim.righthand.application.core.enums.ScriptStatusEnum;
import cn.tolim.righthand.application.core.enums.ScriptTypeEnum;
import cn.tolim.righthand.application.core.enums.StoryboardShotDensityEnum;
import cn.tolim.righthand.application.core.enums.VideoStyleTypeEnum;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class EnumDictRegistry {

    private static final Map<String, Entry> REGISTRY = new LinkedHashMap<>();

    static {
        register(PromptTypeEnum.class, "提示词分类");
        register(ModelTypeEnum.class, "AI模型分类");
        register(GenerateModeEnum.class, "AI模型生成模式");
        register(GenTypeEnum.class, "生成类型");
        register(CreationModeEnum.class, "创作模式");
        register(ProjectStatusEnum.class, "项目状态");
        register(EpisodeStatusEnum.class, "剧集状态");
        register(ScriptStatusEnum.class, "脚本状态");
        register(ScriptTypeEnum.class, "脚本类型");
        register(VideoStyleTypeEnum.class, "视频风格类型");
        register(StoryboardShotDensityEnum.class, "分镜镜头密度");
        register(GenModeEnum.class, "生成模式");
        register(ProjectTypeEnum.class, "项目类型");
        register(AssetSourceTypeEnum.class, "素材来源类型");
        register(AssetTypeEnum.class, "素材类型");
        register(AudioSourceEnum.class, "音频来源");
        register(MediaTypeEnum.class, "媒体类型");
        register(ProductTypeEnum.class, "产品类型");
        register(AspectRatioEnum.class, "宽高比");
        register(CreationStepEnum.class, "创作步骤");
        register(GenResultTargetEnum.class, "生成结果目标");
        register(CommonEnableStatusEnum.class, "通用启用状态");
        register(CommonYesNoEnum.class, "通用是否");
        register(DirectorRecordingResolutionEnum.class, "录制清晰度");
    }

    private EnumDictRegistry() {}

    private static void register(Class<? extends Enum<?>> clazz, String desc) {
        REGISTRY.put(clazz.getSimpleName(), new Entry(clazz, desc));
    }

    public static boolean contains(String enumType) {
        return enumType != null && REGISTRY.containsKey(enumType);
    }

    public static Entry get(String enumType) {
        return enumType == null ? null : REGISTRY.get(enumType);
    }

    public static Map<String, Entry> all() {
        return Collections.unmodifiableMap(REGISTRY);
    }

    public static final class Entry {
        private final Class<? extends Enum<?>> clazz;
        private final String desc;

        public Entry(Class<? extends Enum<?>> clazz, String desc) {
            this.clazz = clazz;
            this.desc = desc;
        }

        public Class<? extends Enum<?>> getClazz() {
            return clazz;
        }

        public String getDesc() {
            return desc;
        }
    }
}
