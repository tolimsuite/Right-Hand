package cn.tolim.righthand.application.core.media.dto;

import lombok.Data;

@Data
public class CallbackRequest {

    private String providerTaskId;

    private String status;

    private String resultUrl;

    private String errorMessage;

    private String rawPayload;
}
