package cn.tolim.righthand.application.core.media.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MediaTaskListItem {

    private Long taskId;

    private Long projectId;

    private Long episodeId;

    private String mediaType;

    private String protocol;

    private String modelName;

    private String prompt;

    private String status;

    @MediaUrl
    private String ossUrl;

    private String textContent;

    private String errorMessage;
    private String errorCode;

    private String errorType;

    private String errorSource;

    private Boolean retryable;

    private String refundStatus;

    private String billingStatus;

    private String settlementUsageSource;

    private BigDecimal actualCost;

    private String createTime;

    private String updateTime;
}
