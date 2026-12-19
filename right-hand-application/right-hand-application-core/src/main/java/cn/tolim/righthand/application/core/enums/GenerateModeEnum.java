package cn.tolim.righthand.application.core.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum GenerateModeEnum {
    TEXT("text", "文本大模型"),

    TEXT_TO_IMAGE("text_to_image", "文生图"),

    IMAGE_TO_IMAGE("image_to_image", "图生图"),

    IMAGE_EDIT("image_edit", "图片编辑"),

    IMAGE_UPSCALE("image_upscale", "图片高清"),

    TEXT_TO_VIDEO("text_to_video", "文生视频"),

    IMAGE_TO_VIDEO("image_to_video", "图生视频"),

    VIDEO_TO_VIDEO("video_to_video", "视频生视频"),

    AUDIO("audio", "音频");

    @EnumValue
    private final String value;

    private final String desc;

    @JsonValue
    public String getValue() {
        return value;
    }

    public static GenerateModeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (GenerateModeEnum e : values()) {
            if (e.getValue().equals(value)) {
                return e;
            }
        }
        return null;
    }
}
