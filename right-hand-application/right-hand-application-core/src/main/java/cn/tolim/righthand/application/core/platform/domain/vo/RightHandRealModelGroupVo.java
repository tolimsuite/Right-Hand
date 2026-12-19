package cn.tolim.righthand.application.core.platform.domain.vo;

import java.io.Serializable;
import java.util.List;
import lombok.Data;

@Data
public class RightHandRealModelGroupVo implements Serializable {
    private static final long serialVersionUID = 1L;

    private String realModelCode;

    private String modelType;

    private Integer activeCount;

    private Integer totalCount;

    private List<RightHandRealModelItemVo> models;
}
