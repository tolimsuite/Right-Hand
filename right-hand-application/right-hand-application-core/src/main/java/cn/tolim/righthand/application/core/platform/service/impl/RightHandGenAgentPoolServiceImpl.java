package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenAgentPool;
import cn.tolim.righthand.application.core.platform.mapper.RightHandGenAgentPoolMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenAgentPoolService;
import cn.tolim.righthand.application.core.platform.service.support.GenerationBindingGuard;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RightHandGenAgentPoolServiceImpl extends ServiceImpl<RightHandGenAgentPoolMapper, RightHandGenAgentPool>
        implements IRightHandGenAgentPoolService {
    private static final String DEL_FLAG_NORMAL = "0";

    @Autowired
    private GenerationBindingGuard bindingGuard;

    @Override
    public RightHandGenAgentPool selectRightHandGenAgentPoolById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandGenAgentPool> selectRightHandGenAgentPoolList(RightHandGenAgentPool query) {
        LambdaQueryWrapper<RightHandGenAgentPool> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandGenAgentPool::getDelFlag, DEL_FLAG_NORMAL);
        if (query != null) {
            if (StrUtil.isNotBlank(query.getStep())) {
                wrapper.eq(RightHandGenAgentPool::getStep, query.getStep());
            }
            if (StrUtil.isNotBlank(query.getBizCategoryCode())) {
                wrapper.eq(RightHandGenAgentPool::getBizCategoryCode, query.getBizCategoryCode());
            }
            if (StrUtil.isNotBlank(query.getCreationMode())) {
                wrapper.eq(RightHandGenAgentPool::getCreationMode, query.getCreationMode());
            }
            if (StrUtil.isNotBlank(query.getScriptType())) {
                wrapper.eq(RightHandGenAgentPool::getScriptType, query.getScriptType());
            }
            if (StrUtil.isNotBlank(query.getStrategy())) {
                wrapper.eq(RightHandGenAgentPool::getStrategy, query.getStrategy());
            }
            if (StrUtil.isNotBlank(query.getAgentCode())) {
                wrapper.like(RightHandGenAgentPool::getAgentCode, query.getAgentCode());
            }
            if (StrUtil.isNotBlank(query.getStatus())) {
                wrapper.eq(RightHandGenAgentPool::getStatus, query.getStatus());
            }
        }
        wrapper.orderByAsc(RightHandGenAgentPool::getStep)
                .orderByAsc(RightHandGenAgentPool::getSortOrder)
                .orderByAsc(RightHandGenAgentPool::getId);
        return this.list(wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int insertRightHandGenAgentPool(RightHandGenAgentPool entity) {
        bindingGuard.lock(
                java.util.Collections.singletonList(entity.getModelCode()),
                java.util.Collections.singletonList(entity.getAgentCode()));
        entity.setDelFlag(DEL_FLAG_NORMAL);
        entity.setCreateBy(currentUser());
        entity.setCreateTime(DateUtils.getNowDate());
        return this.save(entity) ? 1 : 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updateRightHandGenAgentPool(RightHandGenAgentPool entity) {
        bindingGuard.lock(
                java.util.Collections.singletonList(entity.getModelCode()),
                java.util.Collections.singletonList(entity.getAgentCode()));
        entity.setUpdateBy(currentUser());
        entity.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(entity) ? 1 : 0;
    }

    @Override
    public int deleteRightHandGenAgentPoolByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    private String currentUser() {
        try {
            String name = SecurityUtils.getUsername();
            return StrUtil.isBlank(name) ? "system" : name;
        } catch (Exception e) {
            return "system";
        }
    }
}
