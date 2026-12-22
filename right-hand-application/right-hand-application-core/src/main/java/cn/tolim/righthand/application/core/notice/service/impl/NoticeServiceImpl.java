package cn.tolim.righthand.application.core.notice.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.notice.dto.NoticeDetailRequest;
import cn.tolim.righthand.application.core.notice.dto.NoticeListRequest;
import cn.tolim.righthand.application.core.notice.service.INoticeService;
import cn.tolim.righthand.application.core.notice.vo.NoticeDetailVO;
import cn.tolim.righthand.application.core.notice.vo.NoticeListItemVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandNotice;
import cn.tolim.righthand.application.core.platform.service.IRightHandNoticeService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class NoticeServiceImpl implements INoticeService {
    private static final String STATUS_SHOW = "0";
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String FLAG_YES = "1";
    private static final int DEFAULT_PAGE_NUM = 1;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;

    @Resource
    private IRightHandNoticeService rightHandNoticeService;

    @Override
    public IPage<NoticeListItemVO> listNotices(NoticeListRequest request) {
        NoticeListRequest req = Objects.isNull(request) ? new NoticeListRequest() : request;
        int pageNum = Objects.isNull(req.getPageNum()) || req.getPageNum() < 1 ? DEFAULT_PAGE_NUM : req.getPageNum();
        int pageSize = normalizePageSize(req.getPageSize());

        LambdaQueryWrapper<RightHandNotice> wrapper = visibleNotices(new Date());
        wrapper.select(
                RightHandNotice::getId,
                RightHandNotice::getTitle,
                RightHandNotice::getDescription,
                RightHandNotice::getImageUrl,
                RightHandNotice::getIsVideo,
                RightHandNotice::getVideoUrl,
                RightHandNotice::getNoticeType,
                RightHandNotice::getIsTop,
                RightHandNotice::getSortOrder,
                RightHandNotice::getViewCount,
                RightHandNotice::getPublishTime);
        if (StrUtil.isNotBlank(req.getNoticeType())) {
            wrapper.eq(RightHandNotice::getNoticeType, req.getNoticeType());
        }
        if (StrUtil.isNotBlank(req.getKeyword())) {
            wrapper.like(RightHandNotice::getTitle, req.getKeyword());
        }
        wrapper.orderByDesc(RightHandNotice::getIsTop)
                .orderByAsc(RightHandNotice::getSortOrder)
                .orderByDesc(RightHandNotice::getId);

        Page<RightHandNotice> page = new Page<>(pageNum, pageSize);
        IPage<RightHandNotice> result = rightHandNoticeService.page(page, wrapper);

        List<NoticeListItemVO> voList = new ArrayList<>();
        for (RightHandNotice entity : result.getRecords()) {
            voList.add(toListItemVO(entity));
        }
        Page<NoticeListItemVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public NoticeDetailVO getNoticeDetail(NoticeDetailRequest request) {
        if (Objects.isNull(request) || Objects.isNull(request.getId())) {
            log.error(Messages.get("log.application_core.notice.service.impl.notice_service_impl.1"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }

        LambdaQueryWrapper<RightHandNotice> wrapper = visibleNotices(new Date());
        wrapper.select(
                RightHandNotice::getId,
                RightHandNotice::getTitle,
                RightHandNotice::getDescription,
                RightHandNotice::getImageUrl,
                RightHandNotice::getIsVideo,
                RightHandNotice::getVideoUrl,
                RightHandNotice::getContent,
                RightHandNotice::getNoticeType,
                RightHandNotice::getIsTop,
                RightHandNotice::getViewCount,
                RightHandNotice::getPublishTime);
        wrapper.eq(RightHandNotice::getId, request.getId());
        wrapper.last("LIMIT 1");

        RightHandNotice entity =
                rightHandNoticeService.list(wrapper).stream().findFirst().orElse(null);
        if (Objects.isNull(entity)) {
            log.error(Messages.get("log.application_core.notice.service.impl.notice_service_impl.2", request.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.notice.service.impl.notice_service_impl.1"));
        }

        try {
            UpdateWrapper<RightHandNotice> updateWrapper = new UpdateWrapper<>();
            updateWrapper.setSql("view_count = view_count + 1");
            updateWrapper.eq("id", entity.getId());
            rightHandNoticeService.update(null, updateWrapper);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.notice.service.impl.notice_service_impl.3", entity.getId()), e);
        }

        boolean isVideo = Objects.equals(FLAG_YES, entity.getIsVideo());
        long viewCount = (Objects.isNull(entity.getViewCount()) ? 0L : entity.getViewCount()) + 1;
        return NoticeDetailVO.builder()
                .id(entity.getId())
                .title(entity.getTitle())
                .description(entity.getDescription())
                .imageUrl(entity.getImageUrl())
                .isVideo(isVideo)
                .videoUrl(isVideo ? entity.getVideoUrl() : null)
                .content(entity.getContent())
                .noticeType(entity.getNoticeType())
                .isTop(Objects.equals(FLAG_YES, entity.getIsTop()))
                .viewCount(viewCount)
                .publishTime(entity.getPublishTime())
                .build();
    }

    private LambdaQueryWrapper<RightHandNotice> visibleNotices(Date now) {
        return Wrappers.<RightHandNotice>lambdaQuery()
                .eq(RightHandNotice::getStatus, STATUS_SHOW)
                .eq(RightHandNotice::getDelFlag, DEL_FLAG_NORMAL)
                .and(w -> w.isNull(RightHandNotice::getStartTime).or().le(RightHandNotice::getStartTime, now))
                .and(w -> w.isNull(RightHandNotice::getEndTime).or().ge(RightHandNotice::getEndTime, now));
    }

    private NoticeListItemVO toListItemVO(RightHandNotice entity) {
        boolean isVideo = Objects.equals(FLAG_YES, entity.getIsVideo());
        return NoticeListItemVO.builder()
                .id(entity.getId())
                .title(entity.getTitle())
                .description(entity.getDescription())
                .imageUrl(entity.getImageUrl())
                .isVideo(isVideo)
                .videoUrl(isVideo ? entity.getVideoUrl() : null)
                .noticeType(entity.getNoticeType())
                .isTop(Objects.equals(FLAG_YES, entity.getIsTop()))
                .sortOrder(entity.getSortOrder())
                .viewCount(entity.getViewCount())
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
