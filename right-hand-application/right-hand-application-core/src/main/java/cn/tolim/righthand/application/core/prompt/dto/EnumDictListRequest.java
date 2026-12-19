package cn.tolim.righthand.application.core.prompt.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class EnumDictListRequest {

    @NotEmpty(message = "类型不能为空")
    private List<String> enumTypes;
}
