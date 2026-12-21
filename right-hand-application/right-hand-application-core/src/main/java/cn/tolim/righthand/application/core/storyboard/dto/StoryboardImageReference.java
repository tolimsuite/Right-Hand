package cn.tolim.righthand.application.core.storyboard.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(
        description =
                "Storyboard reference image. Use imageId for project form images and the site's storage path for imported images.")
public record StoryboardImageReference(
        Integer index,
        String name,
        @JsonSerialize(using = ToStringSerializer.class) Long imageId,
        String sourceUrl) {}
