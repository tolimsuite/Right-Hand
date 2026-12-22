package cn.tolim.righthand.application.core.faq.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.faq.dto.FaqDetailRequest;
import cn.tolim.righthand.application.core.faq.dto.FaqListRequest;
import cn.tolim.righthand.application.core.faq.service.IFaqService;
import cn.tolim.righthand.application.core.faq.vo.FaqDetailVO;
import cn.tolim.righthand.application.core.faq.vo.FaqListItemVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandFaq;
import cn.tolim.righthand.application.core.platform.service.IRightHandFaqService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class FaqServiceImpl implements IFaqService {
    private static final String STATUS_SHOW = "0";
    private static final String DEL_FLAG_NORMAL = "0";
    private static final int DEFAULT_PAGE_NUM = 1;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;

    @Resource
    private IRightHandFaqService rightHandFaqService;

    @Override
    public IPage<FaqListItemVO> listFaqs(FaqListRequest request) {
        FaqListRequest req = Objects.isNull(request) ? new FaqListRequest() : request;
        int pageNum = Objects.isNull(req.getPageNum()) || req.getPageNum() < 1 ? DEFAULT_PAGE_NUM : req.getPageNum();
        int pageSize = normalizePageSize(req.getPageSize());

        LambdaQueryWrapper<RightHandFaq> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandFaq::getId,
                RightHandFaq::getTitle,
                RightHandFaq::getCategory,
                RightHandFaq::getSortOrder,
                RightHandFaq::getViewCount,
                RightHandFaq::getPublishTime);
        wrapper.eq(RightHandFaq::getStatus, STATUS_SHOW);
        wrapper.eq(RightHandFaq::getDelFlag, DEL_FLAG_NORMAL);
        if (StrUtil.isNotBlank(req.getCategory())) {
            wrapper.eq(RightHandFaq::getCategory, req.getCategory());
        }
        if (StrUtil.isNotBlank(req.getKeyword())) {
            wrapper.like(RightHandFaq::getTitle, req.getKeyword());
        }
        wrapper.orderByAsc(RightHandFaq::getSortOrder).orderByDesc(RightHandFaq::getId);

        Page<RightHandFaq> page = new Page<>(pageNum, pageSize);
        IPage<RightHandFaq> result = rightHandFaqService.page(page, wrapper);

        List<FaqListItemVO> voList = new ArrayList<>();
        for (RightHandFaq entity : result.getRecords()) {
            voList.add(FaqListItemVO.builder()
                    .id(entity.getId())
                    .title(entity.getTitle())
                    .category(entity.getCategory())
                    .sortOrder(entity.getSortOrder())
                    .viewCount(entity.getViewCount())
                    .publishTime(entity.getPublishTime())
                    .build());
        }

        Page<FaqListItemVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public FaqDetailVO getFaqDetail(FaqDetailRequest request) {
        if (Objects.isNull(request) || Objects.isNull(request.getId())) {
            log.error(Messages.get("log.application_core.faq.service.impl.faq_service_impl.1"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }

        LambdaQueryWrapper<RightHandFaq> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandFaq::getId,
                RightHandFaq::getTitle,
                RightHandFaq::getCategory,
                RightHandFaq::getContent,
                RightHandFaq::getViewCount,
                RightHandFaq::getPublishTime);
        wrapper.eq(RightHandFaq::getId, request.getId());
        wrapper.eq(RightHandFaq::getStatus, STATUS_SHOW);
        wrapper.eq(RightHandFaq::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.last("LIMIT 1");

        RightHandFaq entity =
                rightHandFaqService.list(wrapper).stream().findFirst().orElse(null);
        if (Objects.isNull(entity)) {
            log.error(Messages.get("log.application_core.faq.service.impl.faq_service_impl.2", request.getId()));
            throw new ServiceException(Messages.get("error.application_core.faq.service.impl.faq_service_impl.1"));
        }

        try {
            UpdateWrapper<RightHandFaq> updateWrapper = new UpdateWrapper<>();
            updateWrapper.setSql("view_count = view_count + 1");
            updateWrapper.eq("id", entity.getId());
            rightHandFaqService.update(null, updateWrapper);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.faq.service.impl.faq_service_impl.3", entity.getId()), e);
        }

        long viewCount = (entity.getViewCount() == null ? 0L : entity.getViewCount()) + 1;
        return FaqDetailVO.builder()
                .id(entity.getId())
                .title(entity.getTitle())
                .category(entity.getCategory())
                .content(entity.getContent())
                .viewCount(viewCount)
                .publishTime(entity.getPublishTime())
                .build();
    }

    private int normalizePageSize(Integer pageSize) {
        if (Objects.isNull(pageSize) || pageSize < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }
}
