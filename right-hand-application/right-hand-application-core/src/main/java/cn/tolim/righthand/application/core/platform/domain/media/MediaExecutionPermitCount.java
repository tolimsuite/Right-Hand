package cn.tolim.righthand.application.core.platform.domain.media;

import lombok.Data;

@Data
public class MediaExecutionPermitCount {
    private String modelCode;
    private Long providerId;
    private Long activeCount;
}
