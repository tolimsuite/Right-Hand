package cn.tolim.righthand.application.core.canvas.dto;

import lombok.Data;

/** Synchronous audio editing request from the free canvas audio node toolbar. */
@Data
public class CanvasAudioOperationRequest {
    private String nodeId;

    private String targetNodeId;

    /** TRIM, SPEED or CUSTOM_SPLIT. */
    private String operation;

    private String sourceAudioUrl;

    private Long sourceRecordId;

    private Long projectId;

    private Long episodeId;

    private Parameters parameters;

    @Data
    public static class Parameters {
        private ClipRange clipRange;

        private Double speed;

        private Boolean preservePitch;

        private String instruction;
    }

    @Data
    public static class ClipRange {
        private Double startSeconds;

        private Double endSeconds;
    }
}
