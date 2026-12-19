package cn.tolim.righthand.application.core.projectgenconfig.matrix.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GenPoolOptionsVO {

    private String bizCategoryCode;

    private List<SelectOption> agents;

    private List<GenPoolModelOptionVO> models;
}
