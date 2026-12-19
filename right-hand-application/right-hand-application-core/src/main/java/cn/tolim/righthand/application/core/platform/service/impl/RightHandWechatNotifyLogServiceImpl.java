package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandWechatNotifyLog;
import cn.tolim.righthand.application.core.platform.mapper.RightHandWechatNotifyLogMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandWechatNotifyLogService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandWechatNotifyLogServiceImpl
        extends ServiceImpl<RightHandWechatNotifyLogMapper, RightHandWechatNotifyLog>
        implements IRightHandWechatNotifyLogService {}
