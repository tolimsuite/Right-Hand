package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandRolePropSceneService extends IService<RightHandRolePropScene> {
    String normalizeAssetName(String name);

    void validateActiveNameAvailable(Long projectId, Long userId, String assetType, String name, Long excludeId);

    public RightHandRolePropScene selectRightHandRolePropSceneById(Long id);

    public List<RightHandRolePropScene> selectRightHandRolePropSceneList(RightHandRolePropScene rightHandRolePropScene);

    public int insertRightHandRolePropScene(RightHandRolePropScene rightHandRolePropScene);

    public int updateRightHandRolePropScene(RightHandRolePropScene rightHandRolePropScene);

    public int deleteRightHandRolePropSceneByIds(Long[] ids);

    public int deleteRightHandRolePropSceneById(Long id);
}
