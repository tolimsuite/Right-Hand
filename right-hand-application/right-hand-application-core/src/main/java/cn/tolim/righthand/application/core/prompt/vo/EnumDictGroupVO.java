package cn.tolim.righthand.application.core.prompt.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class EnumDictGroupVO {

    private String enumType;

    private List<EnumDictItemVO> items;
}
