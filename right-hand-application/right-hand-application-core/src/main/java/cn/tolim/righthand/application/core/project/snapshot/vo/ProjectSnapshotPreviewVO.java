package cn.tolim.righthand.application.core.project.snapshot.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ProjectSnapshotPreviewVO {
    private Long projectId;
    private String projectName;
    private String projectType;
    private Long snapshotId;
    private Integer revisionNo;
    private Integer schemaVersion;
    private String snapshotHash;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date publishedAt;

    private Boolean allowPreview;
    private Boolean allowCopy;
    private String copyLabel;
    private List<FlowNode> nodes;
    private List<FlowEdge> edges;

    @Data
    @Builder
    public static class FlowNode {
        private String id;
        private String type;
        private String stage;
        private String title;
        private Integer order;
        private String contract;
        private String sourceEndpoint;
        private Object data;
        private Map<String, Object> snapshotMeta;
    }

    @Data
    @Builder
    public static class FlowEdge {
        private String id;
        private String source;
        private String target;
        private String relation;
    }
}
