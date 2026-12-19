package cn.tolim.righthand.application.core.enums;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public enum AssetCenterCategoryEnum {
    SCRIPT("script", "剧本"),
    ROLE("role", "角色"),
    SCENE("scene", "场景"),
    PROP("prop", "道具"),
    ROLE_SETTING("role_setting", "角色设定"),
    SCENE_SETTING("scene_setting", "场景设定"),
    PROP_SETTING("prop_setting", "道具设定"),
    ROLE_IMAGE("role_image", "角色图"),
    SCENE_IMAGE("scene_image", "场景图"),
    PROP_IMAGE("prop_image", "道具图"),
    STORYBOARD_SCRIPT("storyboard_script", "分镜脚本"),
    STORYBOARD_IMAGE("storyboard_image", "分镜脚本图"),
    STORYBOARD_VIDEO("storyboard_video", "分镜视频"),
    DUBBING("dubbing", "配音"),
    PREVIEW_VIDEO("preview_video", "预览视频");

    private final String code;

    private final String name;

    AssetCenterCategoryEnum(String code, String name) {
        this.code = code;
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public static AssetCenterCategoryEnum getByCode(String code) {
        if (Objects.isNull(code)) {
            return null;
        }
        for (AssetCenterCategoryEnum item : values()) {
            if (Objects.equals(item.code, code)) {
                return item;
            }
        }
        return null;
    }

    public static boolean isValid(String code) {
        return Objects.nonNull(getByCode(code));
    }

    public static List<String> codes() {
        List<String> list = new ArrayList<>();
        for (AssetCenterCategoryEnum item : values()) {
            list.add(item.code);
        }
        return list;
    }
}
