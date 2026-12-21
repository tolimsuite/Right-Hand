package cn.tolim.righthand.application.core.asset.audio.service.impl;

import cn.hutool.core.io.FileUtil;
import cn.tolim.righthand.application.core.media.util.AudioDurationProber;
import cn.tolim.righthand.application.core.media.util.WavAudioSupport;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import cn.tolim.righthand.application.core.platform.service.IOssBusinessService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioAssetService;
import cn.tolim.righthand.communal.exception.file.InvalidExtensionException;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.file.FileUploadUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
@Slf4j
public class PersonalVoiceAssetService {
    private static final int UPLOADED_AUDIO = 2;
    private static final long MAX_AUDIO_BYTES = 32L * 1024 * 1024;
    private static final Set<String> AUDIO_FORMATS = Set.of("wav", "mp3");

    @Resource
    private IRightHandAudioAssetService audioAssets;

    @Resource
    private IOssBusinessService ossBusinessService;

    @Resource
    private OssTemplate ossTemplate;

    @Resource
    private MediaUrlResolver mediaUrlResolver;

    static void filterPersonalVoices(LambdaQueryWrapper<RightHandAudioAsset> query) {
        query.eq(RightHandAudioAsset::getAudioSource, UPLOADED_AUDIO)
                .isNull(RightHandAudioAsset::getProjectId)
                .isNull(RightHandAudioAsset::getAudioRecordId)
                .isNotNull(RightHandAudioAsset::getDurationMs);
    }

    public Map<Long, RightHandAudioAsset> findOwned(Collection<Long> ids, Long userId) {
        if (ids.isEmpty()) return Map.of();
        LambdaQueryWrapper<RightHandAudioAsset> query = Wrappers.<RightHandAudioAsset>lambdaQuery()
                .select(
                        RightHandAudioAsset::getId,
                        RightHandAudioAsset::getAssetTitle,
                        RightHandAudioAsset::getAvatarUrl,
                        RightHandAudioAsset::getAudioUrl,
                        RightHandAudioAsset::getAudioFormat,
                        RightHandAudioAsset::getDurationMs)
                .eq(RightHandAudioAsset::getUserId, userId)
                .eq(RightHandAudioAsset::getDelFlag, "0")
                .in(RightHandAudioAsset::getId, ids);
        filterPersonalVoices(query);
        return audioAssets.list(query).stream()
                .collect(Collectors.toMap(RightHandAudioAsset::getId, Function.identity()));
    }

    public RightHandAudioAsset requireOwned(Long id, Long userId) {
        RightHandAudioAsset asset = findOwned(List.of(id), userId).get(id);
        if (asset == null)
            throw new ServiceException(
                    Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.1"));
        return asset;
    }

    public Long upload(MultipartFile file, String name, MultipartFile avatar, Long userId) {
        String title = validateName(name);
        validateAvatar(avatar);
        String format = FileUtil.extName(file.getOriginalFilename()).toLowerCase(Locale.ROOT);
        if (!AUDIO_FORMATS.contains(format))
            throw new ServiceException(
                    Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.2"));
        if (file.isEmpty() || file.getSize() > MAX_AUDIO_BYTES) {
            throw new ServiceException(
                    Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.3"));
        }
        Integer duration;
        try {
            byte[] bytes = file.getBytes();
            duration = WavAudioSupport.isWav(bytes) == "wav".equals(format)
                    ? AudioDurationProber.probeDurationMs(bytes)
                    : null;
        } catch (IOException e) {
            throw new ServiceException(
                    Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.4"));
        }
        if (duration == null || duration <= 0)
            throw new ServiceException(
                    Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.5"));

        String audioUrl = store(file, "audio");
        String avatarUrl = null;
        try {
            if (avatar != null) avatarUrl = store(avatar, "image");
            RightHandAudioAsset asset = new RightHandAudioAsset();
            asset.setUserId(userId);
            asset.setAudioSource(UPLOADED_AUDIO);
            asset.setAssetTitle(title);
            asset.setAudioUrl(mediaUrlResolver.toRelativePath(audioUrl));
            asset.setAvatarUrl(avatarUrl == null ? null : mediaUrlResolver.toRelativePath(avatarUrl));
            asset.setDurationMs(duration);
            asset.setAudioFormat(format);
            asset.setFileSize(file.getSize());
            asset.setDelFlag("0");
            asset.setCreateBy(userId.toString());
            asset.setCreateTime(new Date());
            if (!audioAssets.save(asset))
                throw new ServiceException(
                        Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.6"));
            return asset.getId();
        } catch (RuntimeException e) {
            discardUpload(audioUrl);
            discardUpload(avatarUrl);
            throw e;
        }
    }

    public void update(Long id, String name, MultipartFile avatar, boolean resetAvatar, Long userId) {
        requireOwned(id, userId);
        String title = validateName(name);
        if (resetAvatar && avatar != null)
            throw new ServiceException(
                    Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.7"));
        validateAvatar(avatar);
        String avatarUrl = avatar == null ? null : store(avatar, "image");
        try {
            boolean saved = audioAssets.update(Wrappers.<RightHandAudioAsset>lambdaUpdate()
                    .eq(RightHandAudioAsset::getId, id)
                    .eq(RightHandAudioAsset::getUserId, userId)
                    .eq(RightHandAudioAsset::getDelFlag, "0")
                    .set(RightHandAudioAsset::getAssetTitle, title)
                    .set(
                            resetAvatar || avatarUrl != null,
                            RightHandAudioAsset::getAvatarUrl,
                            avatarUrl == null ? null : mediaUrlResolver.toRelativePath(avatarUrl))
                    .set(RightHandAudioAsset::getUpdateBy, userId.toString())
                    .set(RightHandAudioAsset::getUpdateTime, new Date()));
            if (!saved)
                throw new ServiceException(
                        Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.1"));
        } catch (RuntimeException e) {
            discardUpload(avatarUrl);
            throw e;
        }
    }

    private static String validateName(String name) {
        String title = name.strip();
        if (title.isEmpty() || title.length() > 128)
            throw new ServiceException(
                    Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.8"));
        return title;
    }

    private void validateAvatar(MultipartFile avatar) {
        if (avatar == null) return;
        try {
            FileUploadUtils.assertFileTypeAllowed(avatar, new String[] {"png", "jpg", "jpeg"});
        } catch (InvalidExtensionException e) {
            throw new ServiceException(
                    Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.9"));
        }
        ossTemplate.validate(avatar);
    }

    private String store(MultipartFile file, String directory) {
        return ossBusinessService.uploadList(List.of(file), directory).get(0).getUrl();
    }

    private void discardUpload(String url) {
        if (url == null) return;
        try {
            ossBusinessService.deleteListByUrl(List.of(url));
        } catch (RuntimeException e) {
            log.warn(Messages.get("log.application_core.asset.audio.service.impl.personal_voice_asset_service.1"), e);
        }
    }
}
