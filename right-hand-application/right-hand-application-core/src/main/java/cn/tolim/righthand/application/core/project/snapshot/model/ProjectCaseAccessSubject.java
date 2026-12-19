package cn.tolim.righthand.application.core.project.snapshot.model;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ProjectCaseAccessSubject {
    private Long projectId;
    private String projectType;
    private String isPublic;
    private String delFlag;
    private Integer status;
    private String allowPreview;
    private String allowCopy;
    private Long publishedSnapshotId;
}
