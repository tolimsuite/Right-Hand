package cn.tolim.righthand.application.core.asset.audio.service.impl;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioDeleteRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioListRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioRenameRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioUploadRequest;
import cn.tolim.righthand.application.core.asset.audio.service.IReferenceAudioBusinessService;
import cn.tolim.righthand.application.core.asset.audio.vo.ReferenceAudioVO;
import cn.tolim.righthand.application.core.enums.ProjectTypeEnum;
import cn.tolim.righthand.application.core.media.provider.ReferenceAudioLimiter;
import cn.tolim.righthand.application.core.media.util.AudioDurationProber;
import cn.tolim.righthand.application.core.media.util.MediaBytesFetcher;
import cn.tolim.righthand.application.core.media.util.MediaFormatResolver;
import cn.tolim.righthand.application.core.media.util.UploadedMediaPathValidator;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.domain.RightHandReferenceAudio;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.service.IOssBusinessService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandReferenceAudioService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
public class ReferenceAudioBusinessServiceImpl implements IReferenceAudioBusinessService {

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String DEL_FLAG_DELETED = "2";

    private static final String STATUS_NORMAL = "0";

    private static final int DEFAULT_PAGE_NUM = 1;

    private static final int DEFAULT_PAGE_SIZE = 10;

    private static final int MAX_PAGE_SIZE = 100;

    private static final int AUDIO_NAME_MAX_LEN = 128;

    private static final long EPISODE_ID_NONE = 0L;

    private static final String CONFIG_CATEGORY = "referenceAudio";

    private static final String CFG_MAX_PER_PROJECT = "maxPerProject";

    private static final String CFG_MIN_DURATION_SECONDS = "minDurationSeconds";

    private static final String CFG_MAX_DURATION_SECONDS = "maxDurationSeconds";

    private static final int DEFAULT_MAX_PER_PROJECT = 20;

    private static final int DEFAULT_MIN_DURATION_SECONDS = 1;

    private static final int DEFAULT_MAX_DURATION_SECONDS = 300;

    private static final long MILLIS_PER_SECOND = 1000L;

    private static final int MAX_MP3_BYTES_PER_SECOND = 40_000;

    private static final int MAX_PROBE_BYTES = 32 * 1024 * 1024;

    private static final int PROBE_HEADER_SLACK_BYTES = 1024 * 1024;

    @Resource
    private IRightHandReferenceAudioService referenceAudioService;

    @Resource
    private IRightHandComicProjectService comicProjectService;

    @Resource
    private IRightHandComicEpisodeService comicEpisodeService;

    @Resource
    private IRightHandRoleVoiceBindingService roleVoiceBindingService;

    @Resource
    private IRightHandConfigService rightHandConfigService;

    @Resource
    private MediaUrlResolver mediaUrlResolver;

    @Resource
    private IOssBusinessService ossBusinessService;

    @Override
    public ReferenceAudioVO upload(ReferenceAudioUploadRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(userId) || userId <= 0) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.1", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        Long episodeId = resolveOwnedEpisodeId(request.getProjectId(), request.getEpisodeId(), userId);

        String audioName = StrUtil.trim(request.getAudioName());
        if (StrUtil.isBlank(audioName)) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.2",
                    userId,
                    request.getProjectId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.1"));
        }
        if (audioName.length() > AUDIO_NAME_MAX_LEN) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.3",
                    userId,
                    audioName.length()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.2"));
        }

        String relativeUrl = StrUtil.trim(request.getAudioUrl());
        if (!UploadedMediaPathValidator.isLegalRelativePath(relativeUrl)) {
            log.error(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.4",
                    userId,
                    request.getProjectId(),
                    relativeUrl));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.3"));
        }

        String audioFormat = MediaFormatResolver.resolveFormat(relativeUrl);
        if (!ReferenceAudioLimiter.isProbeableFormat(audioFormat)) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.5",
                    userId,
                    relativeUrl,
                    audioFormat,
                    ReferenceAudioLimiter.probeableFormats()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.4"));
        }

        validateQuota(request.getProjectId(), userId);

        int minSeconds = readConfigInt(CFG_MIN_DURATION_SECONDS, DEFAULT_MIN_DURATION_SECONDS);
        int maxSeconds = readConfigInt(CFG_MAX_DURATION_SECONDS, DEFAULT_MAX_DURATION_SECONDS);
        String fullUrl = mediaUrlResolver.toFullUrl(relativeUrl);
        MediaBytesFetcher.Content content = MediaBytesFetcher.fetch(fullUrl, resolveProbeMaxBytes(maxSeconds));
        if (content.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.6",
                    userId,
                    fullUrl));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.5"));
        }
        Integer durationMs = AudioDurationProber.probeDurationMs(content.bytes(), content.truncated());
        if (Objects.isNull(durationMs) || durationMs <= 0) {
            log.error(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.7",
                    userId,
                    fullUrl,
                    audioFormat));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.5"));
        }
        validateDuration(durationMs, minSeconds, maxSeconds, userId, fullUrl);

        Long fileSize = content.truncated() ? null : (long) content.bytes().length;
        return saveReferenceAudio(
                request.getProjectId(), episodeId, userId, audioName, relativeUrl, audioFormat, durationMs, fileSize);
    }

    @Override
    public ReferenceAudioVO uploadFile(MultipartFile file, Long projectId, Long requestedEpisodeId, Long userId) {
        Long episodeId = resolveOwnedEpisodeId(projectId, requestedEpisodeId, userId);
        String fileName = Objects.toString(file.getOriginalFilename(), "");
        String audioFormat = FileUtil.extName(fileName).toLowerCase(Locale.ROOT);
        if (!ReferenceAudioLimiter.isProbeableFormat(audioFormat)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.6"));
        }
        validateQuota(projectId, userId);
        int minSeconds = readConfigInt(CFG_MIN_DURATION_SECONDS, DEFAULT_MIN_DURATION_SECONDS);
        int maxSeconds = readConfigInt(CFG_MAX_DURATION_SECONDS, DEFAULT_MAX_DURATION_SECONDS);
        if (file.isEmpty() || file.getSize() > MAX_PROBE_BYTES) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.7"));
        }
        Integer durationMs;
        try {
            durationMs = AudioDurationProber.probeDurationMs(file.getBytes(), false);
        } catch (IOException e) {
            throw new ServiceException(
                    Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.4"));
        }
        if (durationMs == null || durationMs <= 0) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.8"));
        }
        validateDuration(durationMs, minSeconds, maxSeconds, userId, null);
        String audioName = FileUtil.mainName(fileName);
        audioName = StrUtil.isBlank(audioName) ? "本地配音" : StrUtil.subPre(audioName, AUDIO_NAME_MAX_LEN);
        String uploadedUrl =
                ossBusinessService.uploadList(List.of(file), "audio").get(0).getUrl();
        try {
            return saveReferenceAudio(
                    projectId,
                    episodeId,
                    userId,
                    audioName,
                    mediaUrlResolver.toRelativePath(uploadedUrl),
                    audioFormat,
                    durationMs,
                    file.getSize());
        } catch (RuntimeException e) {
            ossBusinessService.deleteListByUrl(List.of(uploadedUrl));
            throw e;
        }
    }

    private ReferenceAudioVO saveReferenceAudio(
            Long projectId,
            Long episodeId,
            Long userId,
            String audioName,
            String relativeUrl,
            String audioFormat,
            Integer durationMs,
            Long fileSize) {
        Date now = DateUtils.getNowDate();
        String operator = String.valueOf(userId);
        RightHandReferenceAudio entity = new RightHandReferenceAudio();
        entity.setUserId(userId);
        entity.setProjectId(projectId);
        entity.setEpisodeId(episodeId);
        entity.setAudioName(audioName);
        entity.setAudioUrl(relativeUrl);
        entity.setDurationMs(durationMs);
        entity.setAudioFormat(audioFormat);
        entity.setFileSize(fileSize);
        entity.setStatus(STATUS_NORMAL);
        entity.setDelFlag(DEL_FLAG_NORMAL);
        entity.setCreateBy(operator);
        entity.setCreateTime(now);
        entity.setUpdateBy(operator);
        entity.setUpdateTime(now);

        boolean ok;
        try {
            ok = referenceAudioService.save(entity);
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.8",
                            userId,
                            projectId,
                            ex.getMessage()),
                    ex);
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.9"));
        }
        if (!ok) {
            log.error(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.9",
                    userId,
                    projectId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.9"));
        }
        log.info(Messages.get(
                "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.10",
                entity.getId(),
                userId,
                projectId,
                episodeId,
                audioFormat,
                durationMs));
        return toVO(entity);
    }

    @Override
    public IPage<ReferenceAudioVO> list(ReferenceAudioListRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(userId) || userId <= 0) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.11", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        Long episodeId = resolveOwnedEpisodeId(request.getProjectId(), request.getEpisodeId(), userId);

        int pageNum = Objects.isNull(request.getPageNum()) || request.getPageNum() < 1
                ? DEFAULT_PAGE_NUM
                : request.getPageNum();
        int pageSize = normalizePageSize(request.getPageSize());

        LambdaQueryWrapper<RightHandReferenceAudio> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandReferenceAudio::getId,
                RightHandReferenceAudio::getUserId,
                RightHandReferenceAudio::getProjectId,
                RightHandReferenceAudio::getEpisodeId,
                RightHandReferenceAudio::getAudioName,
                RightHandReferenceAudio::getAudioUrl,
                RightHandReferenceAudio::getDurationMs,
                RightHandReferenceAudio::getAudioFormat,
                RightHandReferenceAudio::getFileSize,
                RightHandReferenceAudio::getStatus,
                RightHandReferenceAudio::getCreateTime);
        wrapper.eq(RightHandReferenceAudio::getUserId, userId);
        wrapper.eq(RightHandReferenceAudio::getProjectId, request.getProjectId());
        wrapper.and(inner -> inner.eq(RightHandReferenceAudio::getEpisodeId, episodeId)
                .or()
                .eq(RightHandReferenceAudio::getEpisodeId, EPISODE_ID_NONE));
        if (StrUtil.isNotBlank(request.getAudioName())) {
            wrapper.like(RightHandReferenceAudio::getAudioName, StrUtil.trim(request.getAudioName()));
        }
        wrapper.eq(RightHandReferenceAudio::getStatus, STATUS_NORMAL);
        wrapper.eq(RightHandReferenceAudio::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.orderByDesc(RightHandReferenceAudio::getId);

        IPage<RightHandReferenceAudio> result = referenceAudioService.page(new Page<>(pageNum, pageSize), wrapper);
        List<ReferenceAudioVO> voList = new ArrayList<>(result.getRecords().size());
        for (RightHandReferenceAudio entity : result.getRecords()) {
            voList.add(toVO(entity));
        }
        Page<ReferenceAudioVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rename(ReferenceAudioRenameRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(request.getId()) || Objects.isNull(userId) || userId <= 0) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.12", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        String audioName = StrUtil.trim(request.getAudioName());
        if (StrUtil.isBlank(audioName)) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.13",
                    request.getId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.1"));
        }
        if (audioName.length() > AUDIO_NAME_MAX_LEN) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.14",
                    request.getId(),
                    audioName.length()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.2"));
        }
        RightHandReferenceAudio entity = loadOwned(request.getId(), userId);

        Date now = DateUtils.getNowDate();
        RightHandReferenceAudio update = new RightHandReferenceAudio();
        update.setId(entity.getId());
        update.setAudioName(audioName);
        update.setUpdateBy(String.valueOf(userId));
        update.setUpdateTime(now);
        if (!referenceAudioService.updateById(update)) {
            log.error(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.15",
                    request.getId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.9"));
        }
        log.info(Messages.get(
                "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.16",
                entity.getId(),
                userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(ReferenceAudioDeleteRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(request.getId()) || Objects.isNull(userId) || userId <= 0) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.17", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandReferenceAudio entity = loadOwned(request.getId(), userId);

        Date now = DateUtils.getNowDate();
        String operator = String.valueOf(userId);
        RightHandReferenceAudio update = new RightHandReferenceAudio();
        update.setId(entity.getId());
        update.setDelFlag(DEL_FLAG_DELETED);
        update.setUpdateBy(operator);
        update.setUpdateTime(now);
        if (!referenceAudioService.updateById(update)) {
            log.error(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.18",
                    request.getId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.9"));
        }
        clearBindingReference(entity.getId(), userId, operator, now);
        log.info(Messages.get(
                "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.19",
                entity.getId(),
                userId));
    }

    private void clearBindingReference(Long referenceAudioId, Long userId, String operator, Date now) {
        roleVoiceBindingService.update(Wrappers.<RightHandRoleVoiceBinding>lambdaUpdate()
                .eq(RightHandRoleVoiceBinding::getReferenceAudioId, referenceAudioId)
                .eq(RightHandRoleVoiceBinding::getUserId, userId)
                .set(RightHandRoleVoiceBinding::getReferenceAudioId, null)
                .set(RightHandRoleVoiceBinding::getReferenceAudioUrl, null)
                .set(RightHandRoleVoiceBinding::getReferenceAudioDurationMs, null)
                .set(RightHandRoleVoiceBinding::getUpdateBy, operator)
                .set(RightHandRoleVoiceBinding::getUpdateTime, now));
    }

    private RightHandReferenceAudio loadOwned(Long id, Long userId) {
        RightHandReferenceAudio entity = referenceAudioService.getById(id);
        if (Objects.isNull(entity) || Objects.equals(DEL_FLAG_DELETED, entity.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.20",
                    id,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (!Objects.equals(userId, entity.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.21",
                    id,
                    entity.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }
        return entity;
    }

    private Long resolveOwnedEpisodeId(Long projectId, Long episodeId, Long userId) {
        if (Objects.isNull(projectId) || projectId <= 0) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.22",
                    projectId,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.10"));
        }
        RightHandComicProject project = comicProjectService
                .list(Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(RightHandComicProject::getId, RightHandComicProject::getProjectType)
                        .eq(RightHandComicProject::getId, projectId)
                        .eq(RightHandComicProject::getUserId, userId)
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(project)) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.23",
                    projectId,
                    userId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        if (ProjectTypeEnum.MOVIE.getValue().equals(project.getProjectType())) {
            return EPISODE_ID_NONE;
        }
        if (Objects.isNull(episodeId) || episodeId <= 0) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.24",
                    projectId,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.11"));
        }
        RightHandComicEpisode episode = comicEpisodeService
                .list(Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .select(RightHandComicEpisode::getId)
                        .eq(RightHandComicEpisode::getId, episodeId)
                        .eq(RightHandComicEpisode::getProjectId, projectId)
                        .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(episode)) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.25",
                    projectId,
                    episodeId,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.12"));
        }
        return episodeId;
    }

    private int resolveProbeMaxBytes(int maxDurationSeconds) {
        long audioBytes = (long) maxDurationSeconds * MAX_MP3_BYTES_PER_SECOND;
        return (int) Math.min(audioBytes + PROBE_HEADER_SLACK_BYTES, MAX_PROBE_BYTES);
    }

    private void validateDuration(Integer durationMs, int minSeconds, int maxSeconds, Long userId, String fullUrl) {
        if (durationMs < minSeconds * MILLIS_PER_SECOND || durationMs > maxSeconds * MILLIS_PER_SECOND) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.26",
                    userId,
                    fullUrl,
                    durationMs,
                    minSeconds,
                    maxSeconds));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.13"));
        }
    }

    private void validateQuota(Long projectId, Long userId) {
        int maxPerProject = readConfigInt(CFG_MAX_PER_PROJECT, DEFAULT_MAX_PER_PROJECT);
        long used = referenceAudioService.count(Wrappers.<RightHandReferenceAudio>lambdaQuery()
                .eq(RightHandReferenceAudio::getUserId, userId)
                .eq(RightHandReferenceAudio::getProjectId, projectId)
                .eq(RightHandReferenceAudio::getDelFlag, DEL_FLAG_NORMAL));
        if (used >= maxPerProject) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.27",
                    userId,
                    projectId,
                    used,
                    maxPerProject));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.14"));
        }
    }

    private int readConfigInt(String configName, int defaultValue) {
        try {
            RightHandConfig config = rightHandConfigService
                    .list(Wrappers.<RightHandConfig>lambdaQuery()
                            .select(RightHandConfig::getConfigValue)
                            .eq(RightHandConfig::getCategory, CONFIG_CATEGORY)
                            .eq(RightHandConfig::getConfigName, configName)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(config) && StrUtil.isNotBlank(config.getConfigValue())) {
                int value = Integer.parseInt(StrUtil.trim(config.getConfigValue()));
                return value > 0 ? value : defaultValue;
            }
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.asset.audio.service.impl.reference_audio_business_service_impl.28",
                    configName,
                    defaultValue,
                    ex.getMessage()));
        }
        return defaultValue;
    }

    private int normalizePageSize(Integer pageSize) {
        if (Objects.isNull(pageSize) || pageSize <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    private ReferenceAudioVO toVO(RightHandReferenceAudio entity) {
        ReferenceAudioVO vo = new ReferenceAudioVO();
        vo.setId(entity.getId());
        vo.setUserId(entity.getUserId());
        vo.setProjectId(entity.getProjectId());
        vo.setEpisodeId(entity.getEpisodeId());
        vo.setAudioName(entity.getAudioName());
        vo.setAudioUrl(entity.getAudioUrl());
        vo.setDurationMs(entity.getDurationMs());
        vo.setAudioFormat(entity.getAudioFormat());
        vo.setFileSize(entity.getFileSize());
        vo.setStatus(entity.getStatus());
        vo.setCreateTime(entity.getCreateTime());
        return vo;
    }
}
