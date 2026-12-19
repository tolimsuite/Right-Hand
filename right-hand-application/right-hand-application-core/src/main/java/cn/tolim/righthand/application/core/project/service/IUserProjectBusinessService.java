package cn.tolim.righthand.application.core.project.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.project.dto.UserProjectCreateRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectPublishRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectQueryRequest;
import cn.tolim.righthand.application.core.project.dto.UserProjectUpdateRequest;
import cn.tolim.righthand.application.core.project.vo.UserProjectVO;
import java.util.List;

public interface IUserProjectBusinessService {
    List<RightHandComicProject> selectUserProjectList(UserProjectQueryRequest request, Long userId);

    RightHandComicProject selectUserProjectById(Long id, Long userId);

    RightHandComicProject insertUserProject(UserProjectCreateRequest request, Long userId);

    RightHandComicProject updateUserProject(UserProjectUpdateRequest request, Long userId);

    int softDeleteUserProjectById(Long id, Long userId);

    RightHandComicProject submitAudit(Long id, Long userId);

    RightHandComicProject publishProject(UserProjectPublishRequest request, Long userId);

    RightHandComicProject unpublishProject(Long id, Long userId);

    List<UserProjectVO> convertToVOList(List<RightHandComicProject> projects);

    UserProjectVO convertToVO(RightHandComicProject project);
}
