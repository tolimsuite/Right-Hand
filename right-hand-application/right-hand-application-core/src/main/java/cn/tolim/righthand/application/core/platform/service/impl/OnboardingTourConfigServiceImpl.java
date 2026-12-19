package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandOnboardingTourConfig;
import cn.tolim.righthand.application.core.platform.mapper.OnboardingTourConfigMapper;
import cn.tolim.righthand.application.core.platform.service.IOnboardingTourConfigService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class OnboardingTourConfigServiceImpl
        extends ServiceImpl<OnboardingTourConfigMapper, RightHandOnboardingTourConfig>
        implements IOnboardingTourConfigService {}
