package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandNotice;
import cn.tolim.righthand.application.core.platform.mapper.RightHandNoticeMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandNoticeService;
import cn.tolim.righthand.application.core.platform.util.RichTextSanitizer;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class RightHandNoticeServiceImpl extends ServiceImpl<RightHandNoticeMapper, RightHandNotice>
        implements IRightHandNoticeService {
    @Override
    public RightHandNotice selectRightHandNoticeById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandNotice> selectRightHandNoticeList(RightHandNotice rightHandNotice) {
        LambdaQueryWrapper<RightHandNotice> wrapper = Wrappers.lambdaQuery();
        if (Objects.nonNull(rightHandNotice)) {
            if (StrUtil.isNotBlank(rightHandNotice.getTitle())) {
                wrapper.like(RightHandNotice::getTitle, rightHandNotice.getTitle());
            }
            if (StrUtil.isNotBlank(rightHandNotice.getNoticeType())) {
                wrapper.eq(RightHandNotice::getNoticeType, rightHandNotice.getNoticeType());
            }
            if (StrUtil.isNotBlank(rightHandNotice.getIsVideo())) {
                wrapper.eq(RightHandNotice::getIsVideo, rightHandNotice.getIsVideo());
            }
            if (StrUtil.isNotBlank(rightHandNotice.getStatus())) {
                wrapper.eq(RightHandNotice::getStatus, rightHandNotice.getStatus());
            }
        }
        wrapper.orderByDesc(RightHandNotice::getIsTop)
                .orderByAsc(RightHandNotice::getSortOrder)
                .orderByDesc(RightHandNotice::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandNotice(RightHandNotice rightHandNotice) {
        rightHandNotice.setContent(RichTextSanitizer.sanitize(rightHandNotice.getContent()));
        if (StrUtil.isBlank(rightHandNotice.getDelFlag())) {
            rightHandNotice.setDelFlag("0");
        }
        rightHandNotice.setCreateTime(DateUtils.getNowDate());
        rightHandNotice.setCreateBy(SecurityUtils.getUsername());
        return this.save(rightHandNotice) ? 1 : 0;
    }

    @Override
    public int updateRightHandNotice(RightHandNotice rightHandNotice) {
        rightHandNotice.setContent(RichTextSanitizer.sanitize(rightHandNotice.getContent()));
        rightHandNotice.setUpdateTime(DateUtils.getNowDate());
        rightHandNotice.setUpdateBy(SecurityUtils.getUsername());
        return this.updateById(rightHandNotice) ? 1 : 0;
    }

    @Override
    public int deleteRightHandNoticeByIds(Long[] ids) {
        if (Objects.isNull(ids) || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandNoticeById(Long id) {
        if (Objects.isNull(id)) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
