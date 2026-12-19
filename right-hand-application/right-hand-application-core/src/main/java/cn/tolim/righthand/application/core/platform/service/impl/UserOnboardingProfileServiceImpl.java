package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserOnboardingProfile;
import cn.tolim.righthand.application.core.platform.mapper.UserOnboardingProfileMapper;
import cn.tolim.righthand.application.core.platform.service.IUserOnboardingProfileService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class UserOnboardingProfileServiceImpl
        extends ServiceImpl<UserOnboardingProfileMapper, RightHandUserOnboardingProfile>
        implements IUserOnboardingProfileService {}
