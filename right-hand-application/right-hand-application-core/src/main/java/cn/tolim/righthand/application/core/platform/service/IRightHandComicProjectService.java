package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublicProjectVo;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandPublishItemVo;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandComicProjectService extends IService<RightHandComicProject> {
    public RightHandComicProject selectRightHandComicProjectById(Long id);

    public List<RightHandComicProject> selectRightHandComicProjectList(RightHandComicProject rightHandComicProject);

    public int insertRightHandComicProject(RightHandComicProject rightHandComicProject);

    public int updateRightHandComicProject(RightHandComicProject rightHandComicProject);

    public int deleteRightHandComicProjectByIds(Long[] ids);

    public int deleteRightHandComicProjectById(Long id);

    List<RightHandPublishItemVo> selectPublishItemVoList(
            String publishState, String projectName, String projectType, String keyword);

    List<RightHandPublicProjectVo> selectPublicProjectVoList(String projectName, String projectType);
}
