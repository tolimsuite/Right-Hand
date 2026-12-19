package cn.tolim.righthand.mgt.config.imgmoderation.dto;

import lombok.Data;

@Data
public class ImageModerationConfigSaveRequest {

    private Boolean enabled;

    private String provider;

    private String tencentRegion;

    private String tencentSecretId;

    private String tencentSecretKey;

    private Boolean prioritizeFileUrl;

    private String moderationStage;

    private Boolean blockOnSuggestionReview;

    private Boolean failOpenOnError;

    private Boolean logPassed;

    private Integer logRetentionDays;
}
