package cn.tolim.righthand.application.core.model.dto;

import lombok.Data;

@Data
public class AiModelListRequest {
    private String modelType;

    private String generateMode;
}
