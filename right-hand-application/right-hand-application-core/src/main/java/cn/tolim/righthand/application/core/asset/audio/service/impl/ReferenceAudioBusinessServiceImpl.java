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
            log.info("参考音频登记参数无效, userId={}", userId);
            throw new ServiceException("参数错误");
        }
        Long episodeId = resolveOwnedEpisodeId(request.getProjectId(), request.getEpisodeId(), userId);

        String audioName = StrUtil.trim(request.getAudioName());
        if (StrUtil.isBlank(audioName)) {
            log.info("参考音频登记失败，名称为空, userId={}, projectId={}", userId, request.getProjectId());
            throw new ServiceException("名称不能空");
        }
        if (audioName.length() > AUDIO_NAME_MAX_LEN) {
            log.info("参考音频登记失败，名称过长, userId={}, len={}", userId, audioName.length());
            throw new ServiceException("名称过长");
        }

        String relativeUrl = StrUtil.trim(request.getAudioUrl());
        if (!UploadedMediaPathValidator.isLegalRelativePath(relativeUrl)) {
            log.error(
                    "参考音频路径非法(非本站相对路径/疑似穿越), userId={}, projectId={}, audioUrl={}",
                    userId,
                    request.getProjectId(),
                    relativeUrl);
            throw new ServiceException("音频格式有误");
        }

        String audioFormat = MediaFormatResolver.resolveFormat(relativeUrl);
        if (!ReferenceAudioLimiter.isProbeableFormat(audioFormat)) {
            log.info(
                    "参考音频格式不可解析时长, userId={}, audioUrl={}, format={}, probeable={}",
                    userId,
                    relativeUrl,
                    audioFormat,
                    ReferenceAudioLimiter.probeableFormats());
            throw new ServiceException("格式不支持");
        }

        validateQuota(request.getProjectId(), userId);

        int minSeconds = readConfigInt(CFG_MIN_DURATION_SECONDS, DEFAULT_MIN_DURATION_SECONDS);
        int maxSeconds = readConfigInt(CFG_MAX_DURATION_SECONDS, DEFAULT_MAX_DURATION_SECONDS);
        String fullUrl = mediaUrlResolver.toFullUrl(relativeUrl);
        MediaBytesFetcher.Content content = MediaBytesFetcher.fetch(fullUrl, resolveProbeMaxBytes(maxSeconds));
        if (content.isEmpty()) {
            log.error("参考音频下载为空, userId={}, url={}", userId, fullUrl);
            throw new ServiceException("音频不可用");
        }
        Integer durationMs = AudioDurationProber.probeDurationMs(content.bytes(), content.truncated());
        if (Objects.isNull(durationMs) || durationMs <= 0) {
            log.error("参考音频时长探测失败, userId={}, url={}, format={}", userId, fullUrl, audioFormat);
            throw new ServiceException("音频不可用");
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
            throw new ServiceException("录音格式不支持，可用格式：" + String.join("、", ReferenceAudioLimiter.probeableFormats()));
        }
        validateQuota(projectId, userId);
        int minSeconds = readConfigInt(CFG_MIN_DURATION_SECONDS, DEFAULT_MIN_DURATION_SECONDS);
        int maxSeconds = readConfigInt(CFG_MAX_DURATION_SECONDS, DEFAULT_MAX_DURATION_SECONDS);
        if (file.isEmpty() || file.getSize() > MAX_PROBE_BYTES) {
            throw new ServiceException("录音文件为空或超过 32 MB");
        }
        Integer durationMs;
        try {
            durationMs = AudioDurationProber.probeDurationMs(file.getBytes(), false);
        } catch (IOException e) {
            throw new ServiceException("录音读取失败，请重新上传");
        }
        if (durationMs == null || durationMs <= 0) {
            throw new ServiceException("无法读取录音时长，请检查文件");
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
            log.error("参考音频落库异常, userId={}, projectId={}, err={}", userId, projectId, ex.getMessage(), ex);
            throw new ServiceException("保存失败");
        }
        if (!ok) {
            log.error("参考音频落库失败, userId={}, projectId={}", userId, projectId);
            throw new ServiceException("保存失败");
        }
        log.info(
                "参考音频登记成功, id={}, userId={}, projectId={}, episodeId={}, format={}, durationMs={}",
                entity.getId(),
                userId,
                projectId,
                episodeId,
                audioFormat,
                durationMs);
        return toVO(entity);
    }

    @Override
    public IPage<ReferenceAudioVO> list(ReferenceAudioListRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(userId) || userId <= 0) {
            log.info("参考音频列表参数无效, userId={}", userId);
            throw new ServiceException("参数错误");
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
            log.info("参考音频重命名参数无效, userId={}", userId);
            throw new ServiceException("参数错误");
        }
        String audioName = StrUtil.trim(request.getAudioName());
        if (StrUtil.isBlank(audioName)) {
            log.info("参考音频重命名失败，名称为空, id={}, userId={}", request.getId(), userId);
            throw new ServiceException("名称不能空");
        }
        if (audioName.length() > AUDIO_NAME_MAX_LEN) {
            log.info("参考音频重命名失败，名称过长, id={}, len={}", request.getId(), audioName.length());
            throw new ServiceException("名称过长");
        }
        RightHandReferenceAudio entity = loadOwned(request.getId(), userId);

        Date now = DateUtils.getNowDate();
        RightHandReferenceAudio update = new RightHandReferenceAudio();
        update.setId(entity.getId());
        update.setAudioName(audioName);
        update.setUpdateBy(String.valueOf(userId));
        update.setUpdateTime(now);
        if (!referenceAudioService.updateById(update)) {
            log.error("参考音频重命名写库失败, id={}, userId={}", request.getId(), userId);
            throw new ServiceException("保存失败");
        }
        log.info("参考音频重命名成功, id={}, userId={}", entity.getId(), userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(ReferenceAudioDeleteRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(request.getId()) || Objects.isNull(userId) || userId <= 0) {
            log.info("参考音频删除参数无效, userId={}", userId);
            throw new ServiceException("参数错误");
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
            log.error("参考音频删除写库失败, id={}, userId={}", request.getId(), userId);
            throw new ServiceException("保存失败");
        }
        clearBindingReference(entity.getId(), userId, operator, now);
        log.info("参考音频删除成功, id={}, userId={}", entity.getId(), userId);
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
            log.info("参考音频不存在, id={}, userId={}", id, userId);
            throw new ServiceException("数据不存在");
        }
        if (!Objects.equals(userId, entity.getUserId())) {
            log.info("参考音频无权访问, id={}, owner={}, userId={}", id, entity.getUserId(), userId);
            throw new ServiceException("无权访问");
        }
        return entity;
    }

    private Long resolveOwnedEpisodeId(Long projectId, Long episodeId, Long userId) {
        if (Objects.isNull(projectId) || projectId <= 0) {
            log.info("参考音频项目参数无效, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("项目不能空");
        }
        RightHandComicProject project = comicProjectService.getOne(
                Wrappers.<RightHandComicProject>lambdaQuery()
                        .select(RightHandComicProject::getId, RightHandComicProject::getProjectType)
                        .eq(RightHandComicProject::getId, projectId)
                        .eq(RightHandComicProject::getUserId, userId)
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(project)) {
            log.info("参考音频项目不存在或不属于当前用户, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("项目不存在");
        }
        if (ProjectTypeEnum.MOVIE.getValue().equals(project.getProjectType())) {
            return EPISODE_ID_NONE;
        }
        if (Objects.isNull(episodeId) || episodeId <= 0) {
            log.info("参考音频剧集为空, projectId={}, userId={}", projectId, userId);
            throw new ServiceException("剧集不能空");
        }
        RightHandComicEpisode episode = comicEpisodeService.getOne(
                Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .select(RightHandComicEpisode::getId)
                        .eq(RightHandComicEpisode::getId, episodeId)
                        .eq(RightHandComicEpisode::getProjectId, projectId)
                        .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"),
                false);
        if (Objects.isNull(episode)) {
            log.info("参考音频剧集不存在或不属于该项目, projectId={}, episodeId={}, userId={}", projectId, episodeId, userId);
            throw new ServiceException("剧集不存在");
        }
        return episodeId;
    }

    private int resolveProbeMaxBytes(int maxDurationSeconds) {
        long audioBytes = (long) maxDurationSeconds * MAX_MP3_BYTES_PER_SECOND;
        return (int) Math.min(audioBytes + PROBE_HEADER_SLACK_BYTES, MAX_PROBE_BYTES);
    }

    private void validateDuration(Integer durationMs, int minSeconds, int maxSeconds, Long userId, String fullUrl) {
        if (durationMs < minSeconds * MILLIS_PER_SECOND || durationMs > maxSeconds * MILLIS_PER_SECOND) {
            log.info(
                    "参考音频时长越界, userId={}, url={}, durationMs={}, min={}s, max={}s",
                    userId,
                    fullUrl,
                    durationMs,
                    minSeconds,
                    maxSeconds);
            throw new ServiceException("时长超限");
        }
    }

    private void validateQuota(Long projectId, Long userId) {
        int maxPerProject = readConfigInt(CFG_MAX_PER_PROJECT, DEFAULT_MAX_PER_PROJECT);
        long used = referenceAudioService.count(Wrappers.<RightHandReferenceAudio>lambdaQuery()
                .eq(RightHandReferenceAudio::getUserId, userId)
                .eq(RightHandReferenceAudio::getProjectId, projectId)
                .eq(RightHandReferenceAudio::getDelFlag, DEL_FLAG_NORMAL));
        if (used >= maxPerProject) {
            log.info("参考音频数量超限, userId={}, projectId={}, used={}, max={}", userId, projectId, used, maxPerProject);
            throw new ServiceException("数量超限");
        }
    }

    private int readConfigInt(String configName, int defaultValue) {
        try {
            RightHandConfig config = rightHandConfigService.getOne(
                    Wrappers.<RightHandConfig>lambdaQuery()
                            .select(RightHandConfig::getConfigValue)
                            .eq(RightHandConfig::getCategory, CONFIG_CATEGORY)
                            .eq(RightHandConfig::getConfigName, configName)
                            .last("LIMIT 1"),
                    false);
            if (Objects.nonNull(config) && StrUtil.isNotBlank(config.getConfigValue())) {
                int value = Integer.parseInt(StrUtil.trim(config.getConfigValue()));
                return value > 0 ? value : defaultValue;
            }
        } catch (Exception ex) {
            log.warn("读取参考音频配置失败, configName={}, 用默认值 {}: {}", configName, defaultValue, ex.getMessage());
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
