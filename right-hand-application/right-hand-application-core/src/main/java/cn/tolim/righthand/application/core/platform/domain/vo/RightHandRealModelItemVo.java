package cn.tolim.righthand.application.core.platform.domain.vo;

import java.io.Serializable;
import lombok.Data;

@Data
public class RightHandRealModelItemVo implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    private String modelCode;

    private String modelName;

    private String realModelCode;

    private String modelType;

    private String generateMode;

    private Long providerId;

    private String providerName;

    private String status;

    private Integer priority;
}
