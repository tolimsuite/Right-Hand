package cn.tolim.righthand.application.core.asset.constants;

import java.util.Set;

public final class UserAssetTypeConstants {

    private UserAssetTypeConstants() {}

    public static final Set<String> ALLOWED_ASSET_TYPES = Set.of(
            "reference_character",
            "reference_scene",
            "reference_prop",
            "style",
            "pose",
            "expression",
            "effect",
            "file",
            "mood",
            "camera");

    public static final Set<String> OFFICIAL_ASSET_TYPES = Set.of(
            "reference_character",
            "reference_scene",
            "reference_prop",
            "style",
            "pose",
            "expression",
            "effect",
            "file",
            "mood",
            "camera",
            "bgm");
}
