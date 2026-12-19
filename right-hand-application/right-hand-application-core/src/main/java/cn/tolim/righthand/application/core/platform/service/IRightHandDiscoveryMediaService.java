package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandDiscoveryMedia;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.spring.service.IService;

public interface IRightHandDiscoveryMediaService extends IService<RightHandDiscoveryMedia> {
    int updateByCondition(RightHandDiscoveryMedia entity, Wrapper<RightHandDiscoveryMedia> wrapper);
}
