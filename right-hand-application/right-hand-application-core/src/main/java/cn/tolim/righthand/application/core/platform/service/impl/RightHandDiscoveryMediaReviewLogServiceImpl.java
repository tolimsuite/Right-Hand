package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandDiscoveryMediaReviewLog;
import cn.tolim.righthand.application.core.platform.mapper.RightHandDiscoveryMediaReviewLogMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandDiscoveryMediaReviewLogService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandDiscoveryMediaReviewLogServiceImpl
        extends ServiceImpl<RightHandDiscoveryMediaReviewLogMapper, RightHandDiscoveryMediaReviewLog>
        implements IRightHandDiscoveryMediaReviewLogService {}
