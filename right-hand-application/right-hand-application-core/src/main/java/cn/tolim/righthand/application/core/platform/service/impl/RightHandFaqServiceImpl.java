package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandFaq;
import cn.tolim.righthand.application.core.platform.mapper.RightHandFaqMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandFaqService;
import cn.tolim.righthand.application.core.platform.util.RichTextSanitizer;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RightHandFaqServiceImpl extends ServiceImpl<RightHandFaqMapper, RightHandFaq>
        implements IRightHandFaqService {
    @Override
    public RightHandFaq selectRightHandFaqById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandFaq> selectRightHandFaqList(RightHandFaq rightHandFaq) {
        LambdaQueryWrapper<RightHandFaq> wrapper = Wrappers.lambdaQuery();
        if (rightHandFaq != null) {
            if (StrUtil.isNotBlank(rightHandFaq.getTitle())) {
                wrapper.like(RightHandFaq::getTitle, rightHandFaq.getTitle());
            }
            if (StrUtil.isNotBlank(rightHandFaq.getCategory())) {
                wrapper.eq(RightHandFaq::getCategory, rightHandFaq.getCategory());
            }
            if (StrUtil.isNotBlank(rightHandFaq.getStatus())) {
                wrapper.eq(RightHandFaq::getStatus, rightHandFaq.getStatus());
            }
        }
        wrapper.orderByAsc(RightHandFaq::getSortOrder).orderByDesc(RightHandFaq::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandFaq(RightHandFaq rightHandFaq) {
        rightHandFaq.setContent(RichTextSanitizer.sanitize(rightHandFaq.getContent()));
        if (StrUtil.isBlank(rightHandFaq.getDelFlag())) {
            rightHandFaq.setDelFlag("0");
        }
        rightHandFaq.setCreateTime(DateUtils.getNowDate());
        rightHandFaq.setCreateBy(SecurityUtils.getUsername());
        return this.save(rightHandFaq) ? 1 : 0;
    }

    @Override
    public int updateRightHandFaq(RightHandFaq rightHandFaq) {
        rightHandFaq.setContent(RichTextSanitizer.sanitize(rightHandFaq.getContent()));
        rightHandFaq.setUpdateTime(DateUtils.getNowDate());
        rightHandFaq.setUpdateBy(SecurityUtils.getUsername());
        return this.updateById(rightHandFaq) ? 1 : 0;
    }

    @Override
    public int deleteRightHandFaqByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandFaqById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
