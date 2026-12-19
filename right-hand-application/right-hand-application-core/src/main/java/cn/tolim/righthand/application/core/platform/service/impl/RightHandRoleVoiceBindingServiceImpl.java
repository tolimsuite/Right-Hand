package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.mapper.RightHandRoleVoiceBindingMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandRoleVoiceBindingServiceImpl
        extends ServiceImpl<RightHandRoleVoiceBindingMapper, RightHandRoleVoiceBinding>
        implements IRightHandRoleVoiceBindingService {}
