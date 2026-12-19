package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandDiscoveryMedia;
import cn.tolim.righthand.application.core.platform.mapper.RightHandDiscoveryMediaMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandDiscoveryMediaService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandDiscoveryMediaServiceImpl
        extends ServiceImpl<RightHandDiscoveryMediaMapper, RightHandDiscoveryMedia>
        implements IRightHandDiscoveryMediaService {
    @Override
    public int updateByCondition(RightHandDiscoveryMedia entity, Wrapper<RightHandDiscoveryMedia> wrapper) {
        return baseMapper.update(entity, wrapper);
    }
}
