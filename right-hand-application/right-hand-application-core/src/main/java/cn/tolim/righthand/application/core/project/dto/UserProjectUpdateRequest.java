package cn.tolim.righthand.application.core.project.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserProjectUpdateRequest {

    @NotNull(message = "项目ID不能为空")
    private Long id;

    @Size(max = 100, message = "项目名称不能超过100个字符")
    private String projectName;

    @Size(max = 500, message = "项目描述不能超过500个字符")
    private String projectDesc;

    @MediaUrl
    private String coverUrl;

    private String aspectRatio;

    private String scriptType;

    @Size(max = 100, message = "风格名称过长")
    private String videoStyleType;

    private String videoStyleValue;

    @Size(max = 20, message = "风格来源过长")
    private String styleSource;

    private Long styleAssetId;

    private String defaultGenMode;

    private String defaultCreationMode;

    private Boolean allowPreview;

    private Boolean allowCopy;
}
