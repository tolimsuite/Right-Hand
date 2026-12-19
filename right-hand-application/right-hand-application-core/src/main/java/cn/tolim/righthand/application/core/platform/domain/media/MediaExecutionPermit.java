package cn.tolim.righthand.application.core.platform.domain.media;

import java.util.Date;
import lombok.Data;

@Data
public class MediaExecutionPermit {
    private String token;
    private Long taskId;
    private Long userId;
    private String userBucket;
    private String modelCode;
    private Long providerId;
    private String state;
    private String executionMode;
    private String ownerId;
    private Date leaseUntil;
    private String releaseReason;
    private Date createTime;
    private Date updateTime;
    private Date releasedAt;
}
