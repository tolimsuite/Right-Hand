package cn.tolim.righthand.application.core.project.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.project.service.IProjectContentGuardService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ProjectContentGuardServiceImpl implements IProjectContentGuardService {
    private static final String IS_PUBLIC_YES = "1";

    private static final String DEL_FLAG_NORMAL = "0";

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Override
    public void assertProjectEditable(Long projectId) {
        if (Objects.isNull(projectId)) {
            return;
        }
        RightHandComicProject project = rightHandComicProjectService
                .list(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(RightHandComicProject::getId, RightHandComicProject::getIsPublic)
                        .eq(RightHandComicProject::getId, projectId)
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(project)) {
            return;
        }
        assertProjectEditable(project);
    }

    @Override
    public void assertProjectEditable(RightHandComicProject project) {
        if (Objects.isNull(project)) {
            return;
        }
        if (Objects.equals(IS_PUBLIC_YES, project.getIsPublic())) {
            log.info(Messages.get(
                    "log.application_core.project.service.impl.project_content_guard_service_impl.1", project.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.project_content_guard_service_impl.1"));
        }
    }
}
