package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.math.BigDecimal;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ProviderTaskResult {

    private String status;

    private String resultUrl;

    private String errorMessage;

    @JsonIgnore
    private TaskErrorResult taskError;

    @JsonIgnore
    private String errorDetailJson;

    private String rawErrorMessage;

    private String rawResponse;

    private Boolean querySuccessful;

    private String providerStatus;

    private Boolean terminalConfirmed;

    private List<String> resultUrls;

    @JsonIgnore
    private List<String> persistedResultUrls;

    @JsonIgnore
    private List<String> persistedResultMimeTypes;

    @JsonIgnore
    private List<Long> persistedResultFileSizes;

    private Integer resultCount;

    private Integer videoDurationSeconds;

    private BigDecimal providerCredits;

    private Integer inputVideoSeconds;

    private java.math.BigDecimal videoBillingDurationSeconds;

    private java.math.BigDecimal inputVideoBillingDurationSeconds;

    private Integer inputImageCount;

    private Integer completionTokens;

    private Integer totalTokens;

    private Long outputDurationSeconds;

    private Integer progress;

    private List<AudioOutputItem> audioOutputs;
    private java.util.Map<String, Object> usage;
    private String resultText;
}
