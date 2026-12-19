package cn.tolim.righthand.mgt.config.imagedetection.dto;

import lombok.Data;

@Data
public class ImageDetectionTestRequest {
    private String sourceType;
    private String objectKey;
    private String imageUrl;
}
