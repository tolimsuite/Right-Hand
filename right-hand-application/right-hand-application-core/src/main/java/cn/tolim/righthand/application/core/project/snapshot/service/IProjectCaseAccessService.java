package cn.tolim.righthand.application.core.project.snapshot.service;

import cn.tolim.righthand.application.core.project.snapshot.model.ProjectCaseAccessSubject;
import cn.tolim.righthand.application.core.project.snapshot.vo.ProjectCaseAccessSummary;
import java.util.List;
import java.util.Map;

public interface IProjectCaseAccessService {
    ProjectCaseAccessSummary evaluate(ProjectCaseAccessSubject subject);

    Map<Long, ProjectCaseAccessSummary> evaluateBatch(List<ProjectCaseAccessSubject> subjects);
}
