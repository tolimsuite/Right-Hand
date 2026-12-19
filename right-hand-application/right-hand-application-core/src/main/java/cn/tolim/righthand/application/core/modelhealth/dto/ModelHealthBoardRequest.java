package cn.tolim.righthand.application.core.modelhealth.dto;

import lombok.Data;

@Data
public class ModelHealthBoardRequest {

    private String providerCode;

    private String modelType;

    private Integer pageNum;

    private Integer pageSize;
}
