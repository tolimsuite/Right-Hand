package cn.tolim.righthand.application.core.canvas.publication.domain;

import java.util.Date;
import lombok.Data;

@Data
public class CanvasPublication {
    private Long id;
    private Long projectId;
    private Long ownerUserId;
    private Long workspaceRevision;
    private Long sceneVersion;
    private String operationId;
    private String requestHash;
    private String projectName;
    private String projectDesc;
    private String videoUrl;
    private String coverUrl;
    private String snapshotJson;
    private String contentHash;
    private Boolean allowCopy;
    private String reviewStatus;
    private String reviewReason;
    private Long sourcePublicationId;
    private Long rootPublicationId;
    private Date createTime;
}
