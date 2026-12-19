package cn.tolim.righthand.application.core.prompt.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PromptFileContentVO {

    private String zhContent;

    private String enContent;
}
