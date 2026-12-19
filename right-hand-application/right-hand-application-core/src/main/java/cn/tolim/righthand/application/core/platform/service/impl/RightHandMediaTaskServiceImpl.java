package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandMediaTaskService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandMediaTaskServiceImpl extends ServiceImpl<RightHandMediaTaskMapper, RightHandMediaTask>
        implements IRightHandMediaTaskService {}
