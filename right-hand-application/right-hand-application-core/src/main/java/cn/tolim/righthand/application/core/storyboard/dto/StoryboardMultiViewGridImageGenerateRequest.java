package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardMultiViewGridImageGenerateRequest {
    @NotNull(message = "{validation.application_core.storyboard.dto.delete_gen_record_request.1}")
    private Long storyboardId;

    @NotBlank(message = "{validation.application_core.rps.dto.form_multi_view_image_generate_request.1}")
    private String imageUrl;

    @NotEmpty(
            message =
                    "{validation.application_core.storyboard.dto.storyboard_multi_view_grid_image_generate_request.1}")
    private List<
                    @NotBlank(
                            message =
                                    "{validation.application_core.storyboard.dto.storyboard_multi_view_grid_image_generate_request.2}")
                    String>
            angles;

    @NotBlank(message = "{validation.application_core.rps.dto.form_edit_chat_image_generate_request.4}")
    private String modelCode;

    private String aspectRatio;
}
