package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneForm;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandRolePropSceneFormService extends IService<RightHandRolePropSceneForm> {
    public RightHandRolePropSceneForm selectRightHandRolePropSceneFormById(Long id);

    public List<RightHandRolePropSceneForm> selectRightHandRolePropSceneFormList(
            RightHandRolePropSceneForm rightHandRolePropSceneForm);

    public int insertRightHandRolePropSceneForm(RightHandRolePropSceneForm rightHandRolePropSceneForm);

    public int updateRightHandRolePropSceneForm(RightHandRolePropSceneForm rightHandRolePropSceneForm);

    public int deleteRightHandRolePropSceneFormByIds(Long[] ids);

    public int deleteRightHandRolePropSceneFormById(Long id);
}
