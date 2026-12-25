package cn.tolim.righthand.application.core.media.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MediaTaskResponse {

    private Long taskId;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String workspaceId;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String objectId;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long inputObjectVersion;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String operationId;

    private String mediaType;

    private String protocol;

    private String modelName;

    private String status;

    private Integer queuePosition;

    private TaskEtaVO eta;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String executionPhase;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String queueWaitReason;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String dispatchMode;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean canCancel;

    private String providerTaskId;

    @MediaUrl
    private String originUrl;

    @MediaUrl
    private String ossUrl;

    private String textContent;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String suggestedAspectRatio;

    @lombok.ToString.Exclude
    @com.fasterxml.jackson.annotation.JsonIgnore
    @com.alibaba.fastjson2.annotation.JSONField(serialize = false, deserialize = false)
    private MediaTextGenerateRequest.TextMessageItem toolMessage;

    private Boolean toolContextAvailable;

    private String errorMessage;
    private String errorCode;

    private String errorType;

    private String errorSource;

    private String userMessage;

    private boolean retryable;

    private String refundStatus;

    private String billingStatus;

    private BigDecimal preHoldAmount;

    private BigDecimal actualCost;

    private String settlementUsageSource;

    private String billingMode;

    private Long outputDurationSeconds;

    private java.util.List<cn.tolim.righthand.application.core.media.provider.AudioOutputItem> audioOutputs;
}
