package cn.tolim.righthand.application.core.projectgenconfig.service;

import cn.tolim.righthand.application.core.projectgenconfig.dto.SaveProjectGenConfigRequest;
import cn.tolim.righthand.application.core.projectgenconfig.vo.ProjectGenConfigVO;
import java.util.List;

public interface IProjectGenConfigService {
    List<ProjectGenConfigVO> saveConfig(SaveProjectGenConfigRequest request, Long userId);

    List<ProjectGenConfigVO> listConfig(Long projectId, Long episodeId, Long userId);

    int clearProjectConfig(Long projectId, Long userId);
}
