package cn.tolim.righthand.application.core.voice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class VoiceTagUpsertRequest {
    private Long id;

    @NotBlank(message = "类型不能为空")
    private String tagType;

    @NotBlank(message = "编码不能为空")
    @Size(max = 64, message = "编码过长")
    private String tagCode;

    @NotBlank(message = "名称不能为空")
    @Size(max = 128, message = "名称过长")
    private String tagName;

    private Integer sortOrder;

    private String status;

    @Size(max = 500, message = "备注过长")
    private String remark;
}
