package cn.tolim.righthand.application.core.prompt.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class EnumDictListRequest {

    @NotEmpty(message = "{validation.application_core.prompt.dto.enum_dict_list_request.1}")
    private List<String> enumTypes;
}
