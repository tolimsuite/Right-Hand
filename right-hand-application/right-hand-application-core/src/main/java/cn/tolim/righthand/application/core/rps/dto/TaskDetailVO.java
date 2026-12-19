package cn.tolim.righthand.application.core.rps.dto;

import cn.tolim.righthand.application.core.media.dto.TaskEtaVO;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TaskDetailVO {

    private Long taskId;

    private Long projectId;

    private Long episodeId;

    private String taskType;

    private String status;

    private String inputSnapshot;

    private String resultData;

    private String errorMessage;
    private String errorCode;

    private String errorType;

    private String errorSource;

    private Boolean retryable;

    private String billingStatus;

    private String refundStatus;

    private Integer totalCount;

    private String modelCode;

    private String createTime;

    private String updateTime;

    private Integer queuePosition;

    private TaskEtaVO eta;
}
