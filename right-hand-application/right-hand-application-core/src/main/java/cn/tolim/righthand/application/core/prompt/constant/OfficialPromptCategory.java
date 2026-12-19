package cn.tolim.righthand.application.core.prompt.constant;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class OfficialPromptCategory {

    public static final String COMPOSITION = "composition";
    public static final String SHOT_SIZE = "shot_size";
    public static final String CAMERA_ANGLE = "camera_angle";
    public static final String FOCAL_LENGTH = "focal_length";
    public static final String COLOR_TONE = "color_tone";
    public static final String LIGHTING = "lighting";
    public static final String EXPOSURE_BLUR = "exposure_blur";
    public static final String CAMERA_MOVEMENT = "camera_movement";
    public static final String SHOOTING_TECHNIQUE = "shooting_technique";
    public static final String QUALITY_BASE = "quality_base";
    public static final String NEGATIVE_BASE = "negative_base";

    private static final Map<String, Definition> DEFINITIONS = new LinkedHashMap<>();

    static {
        register(COMPOSITION, "构图方式", 1);
        register(SHOT_SIZE, "景别", 2);
        register(CAMERA_ANGLE, "拍摄角度", 3);
        register(FOCAL_LENGTH, "焦距", 4);
        register(COLOR_TONE, "色调", 5);
        register(LIGHTING, "光线", 6);
        register(EXPOSURE_BLUR, "曝光与虚化", 7);
        register(CAMERA_MOVEMENT, "镜头运动", 8);
        register(SHOOTING_TECHNIQUE, "拍摄技法", 9);
        register(QUALITY_BASE, "质量基础词", 10);
        register(NEGATIVE_BASE, "负面基础词", 11);
    }

    private OfficialPromptCategory() {}

    private static void register(String code, String name, int sortOrder) {
        DEFINITIONS.put(code, new Definition(code, name, sortOrder));
    }

    public static boolean isAllowed(String code) {
        return code != null && DEFINITIONS.containsKey(code);
    }

    public static List<String> codes() {
        return Collections.unmodifiableList(Arrays.asList(DEFINITIONS.keySet().toArray(new String[0])));
    }

    public static String nameOf(String code) {
        Definition def = DEFINITIONS.get(code);
        return def == null ? null : def.name;
    }

    public static Integer sortOrderOf(String code) {
        Definition def = DEFINITIONS.get(code);
        return def == null ? null : def.sortOrder;
    }

    public static List<Definition> all() {
        return Collections.unmodifiableList(Arrays.asList(DEFINITIONS.values().toArray(new Definition[0])));
    }

    public static final class Definition {
        private final String code;
        private final String name;
        private final int sortOrder;

        public Definition(String code, String name, int sortOrder) {
            this.code = code;
            this.name = name;
            this.sortOrder = sortOrder;
        }

        public String getCode() {
            return code;
        }

        public String getName() {
            return name;
        }

        public int getSortOrder() {
            return sortOrder;
        }
    }
}
