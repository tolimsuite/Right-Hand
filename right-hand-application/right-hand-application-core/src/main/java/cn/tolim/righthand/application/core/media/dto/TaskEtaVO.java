package cn.tolim.righthand.application.core.media.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TaskEtaVO {
    private String phase;
    private Integer displayProgress;
    private String progressSource;
    private Long remainingSecondsP50;
    private Long remainingSecondsP90;
    private Long estimatedStartAt;
    private Long estimatedFinishAtP50;
    private Long estimatedFinishAtP90;
    private String confidence;
    private Long sampleCount;
    private Long calculatedAt;
    private Integer totalCount;
    private Integer completedCount;
    private Integer runningCount;
    private Integer queuedCount;
    private Boolean delayed;
    private String predictionVersion;
    private String waitReasonCode;
}
