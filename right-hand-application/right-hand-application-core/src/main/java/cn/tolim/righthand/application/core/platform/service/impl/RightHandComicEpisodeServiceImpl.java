package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicEpisodeMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RightHandComicEpisodeServiceImpl extends ServiceImpl<RightHandComicEpisodeMapper, RightHandComicEpisode>
        implements IRightHandComicEpisodeService {
    @Autowired
    private RightHandComicEpisodeMapper rightHandComicEpisodeMapper;

    @Override
    public RightHandComicEpisode selectRightHandComicEpisodeById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandComicEpisode> selectRightHandComicEpisodeList(RightHandComicEpisode rightHandComicEpisode) {
        LambdaQueryWrapper<RightHandComicEpisode> wrapper = Wrappers.lambdaQuery();
        if (rightHandComicEpisode != null) {
            if (rightHandComicEpisode.getProjectId() != null) {
                wrapper.eq(RightHandComicEpisode::getProjectId, rightHandComicEpisode.getProjectId());
            }
            if (rightHandComicEpisode.getEpisodeNo() != null) {
                wrapper.eq(RightHandComicEpisode::getEpisodeNo, rightHandComicEpisode.getEpisodeNo());
            }
            if (StrUtil.isNotBlank(rightHandComicEpisode.getComicTitle())) {
                wrapper.like(RightHandComicEpisode::getComicTitle, rightHandComicEpisode.getComicTitle());
            }
            if (rightHandComicEpisode.getUserId() != null) {
                wrapper.eq(RightHandComicEpisode::getUserId, rightHandComicEpisode.getUserId());
            }
            if (StrUtil.isNotBlank(rightHandComicEpisode.getGenMode())) {
                wrapper.eq(RightHandComicEpisode::getGenMode, rightHandComicEpisode.getGenMode());
            }
            if (StrUtil.isNotBlank(rightHandComicEpisode.getCreationMode())) {
                wrapper.eq(RightHandComicEpisode::getCreationMode, rightHandComicEpisode.getCreationMode());
            }
            if (rightHandComicEpisode.getCurrentStep() != null) {
                wrapper.eq(RightHandComicEpisode::getCurrentStep, rightHandComicEpisode.getCurrentStep());
            }
            if (rightHandComicEpisode.getStatus() != null) {
                wrapper.eq(RightHandComicEpisode::getStatus, rightHandComicEpisode.getStatus());
            }
        }
        wrapper.orderByAsc(RightHandComicEpisode::getProjectId).orderByAsc(RightHandComicEpisode::getEpisodeNo);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandComicEpisode(RightHandComicEpisode rightHandComicEpisode) {
        rightHandComicEpisode.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandComicEpisode) ? 1 : 0;
    }

    @Override
    public int updateRightHandComicEpisode(RightHandComicEpisode rightHandComicEpisode) {
        rightHandComicEpisode.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandComicEpisode) ? 1 : 0;
    }

    @Override
    public int deleteRightHandComicEpisodeByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandComicEpisodeById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
