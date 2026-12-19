package cn.tolim.righthand.application.core.orchestration.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RetireResourceRequest {
    @Size(max = 100, message = "替代编码长度不能超过100")
    private String replacementCode;

    @AssertTrue(message = "请先确认影响范围")
    private Boolean confirmed;
}
