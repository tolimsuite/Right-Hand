package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.mapper.RightHandStoryboardMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RightHandStoryboardServiceImpl extends ServiceImpl<RightHandStoryboardMapper, RightHandStoryboard>
        implements IRightHandStoryboardService {
    @Autowired
    private RightHandStoryboardMapper rightHandStoryboardMapper;

    @Override
    public RightHandStoryboard selectRightHandStoryboardById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandStoryboard> selectRightHandStoryboardList(RightHandStoryboard rightHandStoryboard) {
        LambdaQueryWrapper<RightHandStoryboard> wrapper = Wrappers.lambdaQuery();
        if (rightHandStoryboard != null) {
            if (rightHandStoryboard.getProjectId() != null) {
                wrapper.eq(RightHandStoryboard::getProjectId, rightHandStoryboard.getProjectId());
            }
            if (rightHandStoryboard.getEpisodeId() != null) {
                wrapper.eq(RightHandStoryboard::getEpisodeId, rightHandStoryboard.getEpisodeId());
            }
            if (rightHandStoryboard.getSourceSceneId() != null) {
                wrapper.eq(RightHandStoryboard::getSourceSceneId, rightHandStoryboard.getSourceSceneId());
            }
            if (rightHandStoryboard.getUserId() != null) {
                wrapper.eq(RightHandStoryboard::getUserId, rightHandStoryboard.getUserId());
            }
            if (rightHandStoryboard.getBatchId() != null) {
                wrapper.eq(RightHandStoryboard::getBatchId, rightHandStoryboard.getBatchId());
            }
            if (StrUtil.isNotBlank(rightHandStoryboard.getSourceSceneCode())) {
                wrapper.eq(RightHandStoryboard::getSourceSceneCode, rightHandStoryboard.getSourceSceneCode());
            }
            if (StrUtil.isNotBlank(rightHandStoryboard.getTitle())) {
                wrapper.like(RightHandStoryboard::getTitle, rightHandStoryboard.getTitle());
            }
        }
        wrapper.orderByAsc(RightHandStoryboard::getProjectId)
                .orderByAsc(RightHandStoryboard::getEpisodeId)
                .orderByAsc(RightHandStoryboard::getSortOrder)
                .orderByAsc(RightHandStoryboard::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandStoryboard(RightHandStoryboard rightHandStoryboard) {
        rightHandStoryboard.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandStoryboard) ? 1 : 0;
    }

    @Override
    public int updateRightHandStoryboard(RightHandStoryboard rightHandStoryboard) {
        rightHandStoryboard.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandStoryboard) ? 1 : 0;
    }

    @Override
    public int deleteRightHandStoryboardByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandStoryboardById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
