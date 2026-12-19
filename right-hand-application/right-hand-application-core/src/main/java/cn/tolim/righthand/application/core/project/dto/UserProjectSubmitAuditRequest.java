package cn.tolim.righthand.application.core.project.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserProjectSubmitAuditRequest {

    @NotNull(message = "项目ID不能为空")
    private Long id;
}
