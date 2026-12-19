package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserOnboardingTour;
import cn.tolim.righthand.application.core.platform.mapper.UserOnboardingTourMapper;
import cn.tolim.righthand.application.core.platform.service.IUserOnboardingTourService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class UserOnboardingTourServiceImpl extends ServiceImpl<UserOnboardingTourMapper, RightHandUserOnboardingTour>
        implements IUserOnboardingTourService {}
