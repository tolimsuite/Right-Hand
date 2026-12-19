package cn.tolim.righthand.application.core.platform.service.impl;

import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboardBatch;
import cn.tolim.righthand.application.core.platform.mapper.RightHandStoryboardBatchMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardBatchService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class RightHandStoryboardBatchServiceImpl
        extends ServiceImpl<RightHandStoryboardBatchMapper, RightHandStoryboardBatch>
        implements IRightHandStoryboardBatchService {}
