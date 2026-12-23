package cn.tolim.righthand.application.core.canvas.dto;

import java.util.List;
import lombok.Data;

/** Requests for the server-side smart edit compose jobs. */
public final class CanvasSmartEditComposeRequests {
    private CanvasSmartEditComposeRequests() {}

    @Data
    public static class Submit {
        private Long projectId;

        private String nodeId;

        private String operationId;

        private String fingerprint;

        private String aspectRatio;

        private Integer width;

        private Integer height;

        private Double durationSeconds;

        private List<String> hiddenTracks;

        private List<Clip> clips;

        private List<Subtitle> subtitles;

        private List<TextItem> texts;
    }

    @Data
    public static class Clip {
        private String clipId;

        /** video, overlay or audio. */
        private String track;

        private Long sourceResourceId;

        private Double timelineStartSeconds;

        private Double rangeStartSeconds;

        private Double rangeEndSeconds;

        private Double volume;

        private OverlayRect overlayRect;

        private Transition transitionOut;
    }

    @Data
    public static class OverlayRect {
        private Double x;

        private Double y;

        private Double w;

        private Double h;
    }

    @Data
    public static class Transition {
        /** cut, fade, dissolve or wipe. */
        private String type;

        private Double durationSeconds;
    }

    @Data
    public static class Subtitle {
        private String id;

        private Double timelineStartSeconds;

        private Double durationSeconds;

        private String text;
    }

    @Data
    public static class TextItem {
        private String id;

        private Double timelineStartSeconds;

        private Double durationSeconds;

        private String text;

        private Double fontSize;

        private String color;

        private OverlayRect rect;

        /** none, fade or slide. */
        private String animation;
    }

    @Data
    public static class Cancel {
        private Long projectId;

        private String nodeId;

        private String jobId;
    }
}
