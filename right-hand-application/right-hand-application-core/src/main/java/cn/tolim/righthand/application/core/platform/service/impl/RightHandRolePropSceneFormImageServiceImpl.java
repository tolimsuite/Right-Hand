package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropSceneFormImage;
import cn.tolim.righthand.application.core.platform.mapper.RightHandRolePropSceneFormImageMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneFormImageService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandRolePropSceneFormImageServiceImpl
        extends ServiceImpl<RightHandRolePropSceneFormImageMapper, RightHandRolePropSceneFormImage>
        implements IRightHandRolePropSceneFormImageService {}
