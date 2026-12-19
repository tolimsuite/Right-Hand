package cn.tolim.righthand.application.core.platform.domain.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class PromptLibQueryDTO {

    private String category;

    private Boolean officialOnly;

    private String status;
}
