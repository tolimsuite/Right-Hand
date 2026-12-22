package cn.tolim.righthand.application.core.platform.vo;

import java.io.Serializable;
import lombok.Data;

/** Outcome of the real upstream check for one configured model. */
@Data
public class ProviderModelVerificationItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final String STATE_VERIFIED = "VERIFIED";
    public static final String STATE_FAILED = "FAILED";
    public static final String STATE_CONFIRMATION_REQUIRED = "CONFIRMATION_REQUIRED";

    private Long modelId;

    private String modelCode;

    private String modelName;

    private String modelType;

    private String state;

    private String message;

    private String details;

    private String mediaStatus;

    private long elapsedMs;
}
