package cn.tolim.righthand.application.core.media.provider;

import java.util.List;
import java.util.Map;
import lombok.Builder;
import lombok.Data;
import lombok.ToString;

@Data
@Builder
public class ProviderSubmitResult {

    private String providerTaskId;

    private String directUrl;

    private String directText;

    @ToString.Exclude
    private String directReasoning;

    @ToString.Exclude
    private cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest.TextMessageItem toolMessage;

    private String rawResponse;

    @ToString.Exclude
    private String errorDetailJson;

    private String confirmedFailureCode;

    private boolean capacityRejected;

    private Integer submissionHttpStatus;
    private String submissionErrorMessage;

    private List<String> resultUrls;

    private List<ImageOutputItem> imageOutputs;

    private Integer resultCount;

    private Map<String, Object> usage;

    private String ossUrl;

    private String audioBase64;

    private Long audioDurationMs;

    private List<AudioOutputItem> audioOutputs;
}
