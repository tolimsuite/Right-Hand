package cn.tolim.righthand.application.core.platform.domain.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SystemPromptUpdateRequest {

    @NotNull(message = "ID不能为空")
    private Long id;

    private String promptName;

    private String promptContent;

    private String promptContentEn;

    private Integer version;

    private Long sortOrder;

    private String status;
}
