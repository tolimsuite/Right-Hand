package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboardShotGroupPlan;
import cn.tolim.righthand.application.core.platform.mapper.RightHandStoryboardShotGroupPlanMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardShotGroupPlanService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandStoryboardShotGroupPlanServiceImpl
        extends ServiceImpl<RightHandStoryboardShotGroupPlanMapper, RightHandStoryboardShotGroupPlan>
        implements IRightHandStoryboardShotGroupPlanService {}
