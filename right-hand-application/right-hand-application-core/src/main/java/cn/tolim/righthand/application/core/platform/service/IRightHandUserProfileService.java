package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandUserProfileVo;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandUserProfileService extends IService<RightHandUserProfile> {
    public RightHandUserProfile selectRightHandUserProfileById(Long id);

    public List<RightHandUserProfile> selectRightHandUserProfileList(RightHandUserProfile rightHandUserProfile);

    public int insertRightHandUserProfile(RightHandUserProfile rightHandUserProfile);

    public int updateRightHandUserProfile(RightHandUserProfile rightHandUserProfile);

    public int deleteRightHandUserProfileByIds(Long[] ids);

    public int deleteRightHandUserProfileById(Long id);

    RightHandUserProfile getByUserId(Long userId);

    RightHandUserProfile getAccountBalanceByUserId(Long userId);

    List<RightHandUserProfileVo> selectUserProfileVoList(RightHandUserProfileVo query);
}
