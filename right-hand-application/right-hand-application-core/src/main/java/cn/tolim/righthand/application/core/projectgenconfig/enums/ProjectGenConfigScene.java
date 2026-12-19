package cn.tolim.righthand.application.core.projectgenconfig.enums;

import cn.hutool.core.util.StrUtil;
import java.util.Objects;
import lombok.Getter;

@Getter
public enum ProjectGenConfigScene {
    CHARACTER_EXTRACT("main_character_extract", "text", false, false, null),
    SCENE_EXTRACT("main_scene_extract", "text", false, false, null),
    PROP_EXTRACT("main_prop_extract", "text", false, false, null),
    CHARACTER_FORM("main_character_form", "text", false, false, null),
    SCENE_FORM("main_scene_form", "text", false, false, null),
    PROP_FORM("main_prop_form", "text", false, false, null),
    CHARACTER_IMAGE("main_character_image", "image", true, true, "textToImage"),
    SCENE_IMAGE("main_scene_image", "image", true, true, "textToImage"),
    PROP_IMAGE("main_prop_image", "image", true, true, "textToImage"),
    CHARACTER_CARD_IMAGE("main_character_card_image", "image", true, true, "imageToImage"),
    STORYBOARD_SCRIPT("main_storyboard_script", "text", false, false, null),
    STORYBOARD_STYLIST("main_storyboard_stylist", "text", false, false, null),
    STORYBOARD_VIDEO_PROMPT("main_storyboard_video_prompt", "text", false, false, null),
    STORYBOARD_VIDEO_PROMPT_IMAGE("main_storyboard_video_prompt_image", "text", false, false, null),

    STORYBOARD_VIDEO_PROMPT_GRID("main_storyboard_video_prompt_grid", "text", false, false, null),
    STORYBOARD_IMAGE("main_storyboard_image", "image", true, true, "imageToImage");

    private final String sceneCode;

    private final String modelType;

    private final boolean needResolution;

    private final boolean needAspectRatio;

    private final String capabilityScene;

    ProjectGenConfigScene(
            String sceneCode,
            String modelType,
            boolean needResolution,
            boolean needAspectRatio,
            String capabilityScene) {
        this.sceneCode = sceneCode;
        this.modelType = modelType;
        this.needResolution = needResolution;
        this.needAspectRatio = needAspectRatio;
        this.capabilityScene = capabilityScene;
    }

    public boolean isImageScene() {
        return Objects.equals("image", modelType);
    }

    public static ProjectGenConfigScene fromCode(String sceneCode) {
        if (StrUtil.isBlank(sceneCode)) {
            return null;
        }
        for (ProjectGenConfigScene scene : values()) {
            if (Objects.equals(scene.sceneCode, sceneCode)) {
                return scene;
            }
        }
        return null;
    }
}
