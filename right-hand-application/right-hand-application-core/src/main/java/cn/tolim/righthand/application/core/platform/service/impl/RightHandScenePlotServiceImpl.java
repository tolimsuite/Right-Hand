package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandScenePlot;
import cn.tolim.righthand.application.core.platform.mapper.RightHandScenePlotMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandScenePlotService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandScenePlotServiceImpl extends ServiceImpl<RightHandScenePlotMapper, RightHandScenePlot>
        implements IRightHandScenePlotService {}
