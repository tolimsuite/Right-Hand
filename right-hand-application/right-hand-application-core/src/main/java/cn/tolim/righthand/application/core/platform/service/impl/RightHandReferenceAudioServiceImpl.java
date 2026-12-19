package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandReferenceAudio;
import cn.tolim.righthand.application.core.platform.mapper.RightHandReferenceAudioMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandReferenceAudioService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandReferenceAudioServiceImpl
        extends ServiceImpl<RightHandReferenceAudioMapper, RightHandReferenceAudio>
        implements IRightHandReferenceAudioService {}
