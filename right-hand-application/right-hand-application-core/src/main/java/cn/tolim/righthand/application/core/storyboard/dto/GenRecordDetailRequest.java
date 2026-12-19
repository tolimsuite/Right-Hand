package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class GenRecordDetailRequest {

    @NotNull(message = "记录ID不能为空")
    private Long id;
}
