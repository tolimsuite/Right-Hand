package cn.tolim.righthand.application.core.banner.service;

import cn.tolim.righthand.application.core.banner.dto.HomeBannerListRequest;
import cn.tolim.righthand.application.core.banner.vo.HomeBannerVO;
import com.baomidou.mybatisplus.core.metadata.IPage;

public interface IHomeBannerService {
    IPage<HomeBannerVO> listEnabledBanners(HomeBannerListRequest request);
}
