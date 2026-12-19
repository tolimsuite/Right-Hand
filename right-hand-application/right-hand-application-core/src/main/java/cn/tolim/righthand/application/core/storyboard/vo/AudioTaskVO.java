package cn.tolim.righthand.application.core.storyboard.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AudioTaskVO {

    private Long id;

    private Long storyboardId;

    private Integer audioSource;

    @MediaUrl
    private String audioUrl;

    private Integer durationMs;

    private String ttsText;

    private Long voiceModelId;

    private String timbreCode;

    private Integer enableLipSync;

    private String status;

    private String errorMessage;

    private String errorCode;

    private String errorType;

    private String errorSource;

    private Boolean retryable;

    private String billingStatus;

    private String refundStatus;

    private Long voiceLibraryId;

    @MediaUrl
    private String syncVideoUrl;

    private String lipSyncStatus;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
