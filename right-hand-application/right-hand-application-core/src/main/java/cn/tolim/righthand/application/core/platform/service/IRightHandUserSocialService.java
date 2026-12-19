package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserSocial;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandUserSocialService extends IService<RightHandUserSocial> {
    public RightHandUserSocial selectRightHandUserSocialById(Long id);

    public List<RightHandUserSocial> selectRightHandUserSocialList(RightHandUserSocial rightHandUserSocial);

    public int insertRightHandUserSocial(RightHandUserSocial rightHandUserSocial);

    public int updateRightHandUserSocial(RightHandUserSocial rightHandUserSocial);

    public int deleteRightHandUserSocialByIds(Long[] ids);

    public int deleteRightHandUserSocialById(Long id);
}
