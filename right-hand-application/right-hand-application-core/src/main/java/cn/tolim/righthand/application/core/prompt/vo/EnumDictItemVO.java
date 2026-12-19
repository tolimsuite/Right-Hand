package cn.tolim.righthand.application.core.prompt.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class EnumDictItemVO {

    private String value;

    private String desc;
}
