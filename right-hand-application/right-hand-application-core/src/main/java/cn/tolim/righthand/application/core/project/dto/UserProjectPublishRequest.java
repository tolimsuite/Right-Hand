package cn.tolim.righthand.application.core.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserProjectPublishRequest {

    @NotNull(message = "项目ID不能为空")
    private Long id;

    @NotBlank(message = "请填写项目描述")
    @Size(max = 500, message = "项目描述过长")
    private String projectDesc;

    @NotBlank(message = "请上传封面图")
    @Size(max = 500, message = "封面地址过长")
    private String coverUrl;
}
