package cn.tolim.righthand.application.core.canvas.publication.domain;

import java.util.Date;
import lombok.Data;

@Data
public class CanvasPublicationFileIntent {
    private String id, scopeId, kind, location, storageIdentity, extension, status;
    private Long publicationId, projectId;
    private Integer attempts;
    private Date expiresAt, nextAttemptAt, createTime, updateTime;
}
