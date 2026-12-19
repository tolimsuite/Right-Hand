package cn.tolim.righthand.application.core.project.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;

public interface IProjectContentGuardService {
    void assertProjectEditable(Long projectId);

    void assertProjectEditable(RightHandComicProject project);
}
