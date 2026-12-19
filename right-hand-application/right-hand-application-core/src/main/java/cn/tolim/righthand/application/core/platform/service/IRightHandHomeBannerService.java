package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandHomeBanner;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandHomeBannerService extends IService<RightHandHomeBanner> {
    RightHandHomeBanner selectRightHandHomeBannerById(Long id);

    List<RightHandHomeBanner> selectRightHandHomeBannerList(RightHandHomeBanner rightHandHomeBanner);

    int insertRightHandHomeBanner(RightHandHomeBanner rightHandHomeBanner);

    int updateRightHandHomeBanner(RightHandHomeBanner rightHandHomeBanner);

    int deleteRightHandHomeBannerByIds(Long[] ids);

    int deleteRightHandHomeBannerById(Long id);
}
