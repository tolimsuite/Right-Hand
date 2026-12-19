package cn.tolim.righthand.communal.moderation.properties;

import lombok.Data;

@Data
public class ImageModerationProperties {
    private boolean enabled = false;

    private String provider = "tencent";

    private String tencentRegion = "ap-shanghai";

    private String tencentSecretId = "";

    private String tencentSecretKey = "";

    private boolean prioritizeFileUrl = true;

    private String moderationStage = "AFTER_UPLOAD";

    private boolean blockOnSuggestionReview = true;

    private boolean failOpenOnError = false;

    private boolean logPassed = false;

    private int logRetentionDays = 90;
}
