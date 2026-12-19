package cn.tolim.righthand.application.core.canvas.publication.domain;

import java.util.Date;
import lombok.Data;

@Data
public class CanvasCopyJob {
    private Long id, userId, publicationId, targetProjectId, totalBytes, completedBytes;
    private String operationId, requestHash, projectName, status, workerToken, errorCode;
    private Integer totalResources, completedResources, attempts;
    private Boolean cancelRequested;
    private Date leaseUntil, createTime, updateTime;
}
