package cn.tolim.righthand.application.core.media.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.util.MediaBytesFetcher;
import cn.tolim.righthand.application.core.media.util.WavAudioSupport;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.oss.entity.UploadResult;
import cn.tolim.righthand.communal.oss.factory.OssFactory;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.annotation.Resource;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class AudioSilencePaddingService {

    private static final int MAX_PADDED_BYTES = 32 * 1024 * 1024;

    private static final String AUDIO_SUFFIX_WAV = ".wav";

    private static final String AUDIO_CONTENT_TYPE_WAV = "audio/wav";

    @Resource
    private MediaUrlResolver mediaUrlResolver;

    public String padWithSilence(String fullUrl, int targetDurationMs) {
        if (StrUtil.isBlank(fullUrl) || targetDurationMs <= 0) {
            return null;
        }
        MediaBytesFetcher.Content content = MediaBytesFetcher.fetch(fullUrl);
        if (content.isEmpty()) {
            log.warn(Messages.get("log.application_core.media.service.audio_silence_padding_service.1", fullUrl));
            return null;
        }
        if (content.truncated()) {
            log.warn(Messages.get("log.application_core.media.service.audio_silence_padding_service.2", fullUrl));
            return null;
        }
        byte[] padded = WavAudioSupport.padWithSilence(content.bytes(), targetDurationMs, MAX_PADDED_BYTES);
        if (Objects.isNull(padded)) {
            return null;
        }
        try {
            UploadResult uploadResult =
                    OssFactory.instance().uploadSuffix(padded, AUDIO_SUFFIX_WAV, AUDIO_CONTENT_TYPE_WAV);
            String paddedUrl = mediaUrlResolver.toFullUrl(uploadResult.getUrl());
            log.info(Messages.get(
                    "log.application_core.media.service.audio_silence_padding_service.3",
                    targetDurationMs,
                    content.bytes().length,
                    padded.length));
            return paddedUrl;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.service.audio_silence_padding_service.4", fullUrl, ex.getMessage()));
            return null;
        }
    }
}
