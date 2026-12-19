package cn.tolim.righthand.application.core.project.snapshot.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ProjectCaseAccessSummary {
    private Boolean canViewProjectContent;
    private String viewProjectContentReasonCode;
    private Boolean canCopyProject;
    private String copyProjectReasonCode;
    private Boolean copyRequiresLogin;
}
