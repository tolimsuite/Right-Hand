package cn.tolim.righthand.application.core.platform.vo;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** Per-provider summary of real upstream model verification. */
@Data
public class ProviderModelVerificationVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long providerId;

    private String providerName;

    private String providerCode;

    private int total;

    private int verified;

    private int failed;

    private int confirmationRequired;

    private long elapsedMs;

    private List<ProviderModelVerificationItemVO> models = new ArrayList<>();
}
