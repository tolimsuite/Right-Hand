package cn.tolim.righthand.application.core.onboarding.service.impl;

import cn.tolim.righthand.application.core.common.constant.OnboardingConstants;
import cn.tolim.righthand.application.core.enums.OnboardingTourStatus;
import cn.tolim.righthand.application.core.onboarding.dto.*;
import cn.tolim.righthand.application.core.onboarding.service.IUserOnboardingService;
import cn.tolim.righthand.application.core.platform.domain.RightHandOnboardingTourConfig;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserOnboardingProfile;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserOnboardingTour;
import cn.tolim.righthand.application.core.platform.mapper.UserOnboardingTourMapper;
import cn.tolim.righthand.application.core.platform.service.IOnboardingTourConfigService;
import cn.tolim.righthand.application.core.platform.service.IUserOnboardingProfileService;
import cn.tolim.righthand.application.core.platform.service.IUserOnboardingTourService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class UserOnboardingServiceImpl implements IUserOnboardingService {

    @Autowired
    private IUserOnboardingProfileService profileService;

    @Autowired
    private IUserOnboardingTourService tourService;

    @Autowired
    private UserOnboardingTourMapper tourMapper;

    @Autowired
    private IOnboardingTourConfigService tourConfigService;

    @Autowired
    private RedisCache redisCache;

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private static final int MAX_SYNC_TOURS = 50;

    @Override
    public OnboardingProgressVO getProgress(Long userId) {
        RightHandUserOnboardingProfile profile = getOrCreateProfile(userId);
        List<RightHandUserOnboardingTour> tours = listUserTours(userId);
        return buildProgressVO(profile, tours);
    }

    @Override
    @Transactional
    public OnboardingReportResultVO report(Long userId, OnboardingProgressReportReq req) {
        validateReportReq(req);
        getOrCreateProfile(userId);
        boolean applied = upsertTour(userId, req);
        return new OnboardingReportResultVO(true, applied);
    }

    @Override
    @Transactional
    public OnboardingProgressVO sync(Long userId, OnboardingProgressSyncReq req) {
        if (req.getTours() == null || req.getTours().isEmpty()) {
            log.info("用户引导-sync-列表为空, userId={}", userId);
            throw new ServiceException("参数错误");
        }
        if (req.getTours().size() > MAX_SYNC_TOURS) {
            log.info(
                    "用户引导-sync-列表超上限, userId={}, size={}, max={}",
                    userId,
                    req.getTours().size(),
                    MAX_SYNC_TOURS);
            throw new ServiceException("同步条数过多");
        }
        getOrCreateProfile(userId);
        for (OnboardingProgressReportReq tourReq : req.getTours()) {
            validateReportReq(tourReq);
            upsertTour(userId, tourReq);
        }
        return getProgress(userId);
    }

    @Override
    @Transactional
    public OnboardingProgressVO reset(Long userId, OnboardingProgressResetReq req) {
        List<String> tourIds = (req != null) ? req.getTourIds() : null;

        if (tourIds == null || tourIds.isEmpty()) {
            LambdaQueryWrapper<RightHandUserOnboardingTour> wrapper = Wrappers.lambdaQuery();
            wrapper.eq(RightHandUserOnboardingTour::getUserId, userId);
            tourService.getBaseMapper().delete(wrapper);
            log.info("用户引导-重置全部: userId={}", userId);
        } else {
            for (String tourId : tourIds) {
                if (!isValidTourId(tourId)) {
                    log.error("用户引导-重置失败-非法tourId: userId={}, tourId={}", userId, tourId);
                    throw new ServiceException("参数错误");
                }
            }
            LambdaQueryWrapper<RightHandUserOnboardingTour> wrapper = Wrappers.lambdaQuery();
            wrapper.eq(RightHandUserOnboardingTour::getUserId, userId);
            wrapper.in(RightHandUserOnboardingTour::getTourId, tourIds);
            tourService.getBaseMapper().delete(wrapper);
            log.info("用户引导-重置指定: userId={}, tourIds={}", userId, tourIds);
        }

        return getProgress(userId);
    }

    @Override
    @Transactional
    public OnboardingProgressVO dismiss(Long userId, OnboardingProgressDismissReq req) {
        RightHandUserOnboardingProfile profile = getOrCreateProfile(userId);
        if (Boolean.TRUE.equals(req.getDismissed())) {
            profile.setGlobalDismissed(1);
            profile.setDismissedAt(DateUtils.getNowDate());
        } else {
            profile.setGlobalDismissed(0);
            profile.setDismissedAt(null);
        }
        profile.setUpdateTime(DateUtils.getNowDate());
        profile.setUpdateBy(String.valueOf(userId));
        profileService.updateById(profile);
        log.info("用户引导-dismiss: userId={}, dismissed={}", userId, req.getDismissed());
        return getProgress(userId);
    }

    private boolean upsertTour(Long userId, OnboardingProgressReportReq req) {
        RightHandUserOnboardingTour existing = tourMapper.selectByUserIdAndTourIdForUpdate(userId, req.getTourId());
        Date clientTime = DateUtils.parseDate(req.getClientUpdatedAt());

        if (existing == null) {
            RightHandUserOnboardingTour tour = buildTour(userId, req, clientTime);
            tourService.save(tour);
            log.info("用户引导-report-新增: userId={}, tourId={}, status={}", userId, req.getTourId(), req.getStatus());
            return true;
        }

        int cmp = clientTime.compareTo(existing.getClientUpdatedAt());
        if (cmp > 0) {
            updateTour(existing, req, clientTime);
            tourService.updateById(existing);
            log.info("用户引导-report-覆盖(时间更新): userId={}, tourId={}, status={}", userId, req.getTourId(), req.getStatus());
            return true;
        } else if (cmp == 0) {
            OnboardingTourStatus newStatus = OnboardingTourStatus.fromCode(req.getStatus());
            OnboardingTourStatus oldStatus = OnboardingTourStatus.fromCode(existing.getStatus());
            if (newStatus != null && oldStatus != null && newStatus.getPriority() > oldStatus.getPriority()) {
                updateTour(existing, req, clientTime);
                tourService.updateById(existing);
                log.info(
                        "用户引导-report-覆盖(优先级): userId={}, tourId={}, {} -> {}",
                        userId,
                        req.getTourId(),
                        oldStatus.getCode(),
                        newStatus.getCode());
                return true;
            }
        }

        log.info(
                "用户引导-report-忽略: userId={}, tourId={}, clientTime={}, dbTime={}",
                userId,
                req.getTourId(),
                req.getClientUpdatedAt(),
                DATE_FORMAT.format(existing.getClientUpdatedAt().toInstant()));
        return false;
    }

    private RightHandUserOnboardingTour buildTour(Long userId, OnboardingProgressReportReq req, Date clientTime) {
        RightHandUserOnboardingTour tour = new RightHandUserOnboardingTour();
        tour.setUserId(userId);
        tour.setTourId(req.getTourId());
        tour.setStatus(req.getStatus());
        tour.setTourVersion(req.getTourVersion());
        tour.setLastStepId(req.getLastStepId());
        tour.setClientUpdatedAt(clientTime);
        return tour;
    }

    private void updateTour(RightHandUserOnboardingTour existing, OnboardingProgressReportReq req, Date clientTime) {
        existing.setStatus(req.getStatus());
        existing.setTourVersion(req.getTourVersion());
        existing.setLastStepId(req.getLastStepId());
        existing.setClientUpdatedAt(clientTime);
    }

    private RightHandUserOnboardingProfile getOrCreateProfile(Long userId) {
        LambdaQueryWrapper<RightHandUserOnboardingProfile> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandUserOnboardingProfile::getUserId, userId);
        RightHandUserOnboardingProfile profile = profileService.getOne(wrapper);
        if (profile == null) {
            profile = new RightHandUserOnboardingProfile();
            profile.setUserId(userId);
            profile.setGlobalDismissed(0);
            profile.setSchemaVersion(OnboardingConstants.ONBOARDING_SCHEMA_VERSION);
            profile.setDelFlag("0");
            Date now = DateUtils.getNowDate();
            profile.setCreateTime(now);
            profile.setCreateBy(String.valueOf(userId));
            profile.setUpdateTime(now);
            profile.setUpdateBy(String.valueOf(userId));
            profileService.save(profile);
        }
        return profile;
    }

    private List<RightHandUserOnboardingTour> listUserTours(Long userId) {
        LambdaQueryWrapper<RightHandUserOnboardingTour> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandUserOnboardingTour::getUserId, userId);
        return tourService.list(wrapper);
    }

    private OnboardingProgressVO buildProgressVO(
            RightHandUserOnboardingProfile profile, List<RightHandUserOnboardingTour> tours) {
        List<OnboardingTourVO> tourVOs = tours.stream()
                .map(t -> OnboardingTourVO.builder()
                        .tourId(t.getTourId())
                        .status(t.getStatus())
                        .tourVersion(t.getTourVersion())
                        .lastStepId(t.getLastStepId())
                        .updatedAt(t.getClientUpdatedAt())
                        .build())
                .collect(Collectors.toList());

        Date maxUpdatedAt = tours.stream()
                .map(RightHandUserOnboardingTour::getClientUpdatedAt)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(profile.getUpdateTime());

        return OnboardingProgressVO.builder()
                .schemaVersion(OnboardingConstants.ONBOARDING_SCHEMA_VERSION)
                .globalDismissed(profile.getGlobalDismissed() != null && profile.getGlobalDismissed() == 1)
                .updatedAt(maxUpdatedAt)
                .tours(tourVOs)
                .build();
    }

    private void validateReportReq(OnboardingProgressReportReq req) {
        if (!isValidTourId(req.getTourId())) {
            throw new ServiceException("参数错误");
        }
        if (OnboardingTourStatus.fromCode(req.getStatus()) == null) {
            throw new ServiceException("引导状态异常");
        }
        if (req.getTourVersion() == null || req.getTourVersion() < 1) {
            throw new ServiceException("参数错误");
        }
        if (StringUtils.isEmpty(req.getClientUpdatedAt())) {
            throw new ServiceException("客户端时间有误");
        }
        if (DateUtils.parseDate(req.getClientUpdatedAt()) == null) {
            throw new ServiceException("客户端时间有误");
        }
    }

    private boolean isValidTourId(String tourId) {
        if (StringUtils.isEmpty(tourId)) {
            return false;
        }
        Set<String> cacheSet = redisCache.getCacheSet(OnboardingConstants.TOUR_CONFIG_CACHE_KEY);
        if (cacheSet == null || cacheSet.isEmpty()) {
            refreshTourIdCache();
            cacheSet = redisCache.getCacheSet(OnboardingConstants.TOUR_CONFIG_CACHE_KEY);
        }
        return cacheSet != null && cacheSet.contains(tourId);
    }

    private void refreshTourIdCache() {
        LambdaQueryWrapper<RightHandOnboardingTourConfig> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandOnboardingTourConfig::getIsEnabled, 1);
        List<RightHandOnboardingTourConfig> configs = tourConfigService.list(wrapper);
        Set<String> tourIds =
                configs.stream().map(RightHandOnboardingTourConfig::getTourId).collect(Collectors.toSet());
        redisCache.deleteObject(OnboardingConstants.TOUR_CONFIG_CACHE_KEY);
        redisCache.setCacheSet(OnboardingConstants.TOUR_CONFIG_CACHE_KEY, tourIds);
        redisCache.expire(OnboardingConstants.TOUR_CONFIG_CACHE_KEY, OnboardingConstants.TOUR_CONFIG_CACHE_TTL);
        log.info("用户引导-刷新Tour白名单缓存: {} 个", tourIds.size());
    }
}
