package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandModelHealthStat;
import cn.tolim.righthand.application.core.platform.mapper.RightHandModelHealthStatMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandModelHealthStatService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandModelHealthStatServiceImpl
        extends ServiceImpl<RightHandModelHealthStatMapper, RightHandModelHealthStat>
        implements IRightHandModelHealthStatService {}
