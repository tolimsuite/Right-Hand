package cn.tolim.righthand.application.core.media.util;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.i18n.Messages;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class AudioDurationProber {

    private static final int[] BITRATE_V1_L3 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};

    private static final int[] BITRATE_V2_L3 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};

    private static final int[] SAMPLE_RATE_V1 = {44100, 48000, 32000};
    private static final int[] SAMPLE_RATE_V2 = {22050, 24000, 16000};
    private static final int[] SAMPLE_RATE_V25 = {11025, 12000, 8000};

    private AudioDurationProber() {}

    public static Integer probeDurationMs(String fullUrl) {
        if (StrUtil.isBlank(fullUrl)) {
            return null;
        }
        MediaBytesFetcher.Content content = MediaBytesFetcher.fetch(fullUrl);
        if (content.isEmpty()) {
            log.warn(Messages.get("log.application_core.media.util.audio_duration_prober.1", fullUrl));
            return null;
        }
        if (content.truncated()) {
            log.warn(Messages.get(
                    "log.application_core.media.util.audio_duration_prober.2",
                    fullUrl,
                    MediaBytesFetcher.DEFAULT_MAX_BYTES));
        }
        return probeDurationMs(content.bytes(), content.truncated());
    }

    public static Integer probeDurationMs(byte[] bytes) {
        return probeDurationMs(bytes, false);
    }

    public static Integer probeDurationMs(byte[] bytes, boolean truncated) {
        if (Objects.isNull(bytes) || bytes.length < 128) {
            return null;
        }
        try {
            if (WavAudioSupport.isWav(bytes)) {
                return WavAudioSupport.durationMs(bytes);
            }
            return parseMp3DurationMs(bytes, truncated);
        } catch (Exception ex) {
            log.warn(Messages.get("log.application_core.media.util.audio_duration_prober.3", ex.getMessage()));
            return null;
        }
    }

    private static Integer parseMp3DurationMs(byte[] bytes, boolean truncated) {
        int offset = 0;
        if (bytes.length > 10 && bytes[0] == 'I' && bytes[1] == 'D' && bytes[2] == '3') {
            int tagSize = ((bytes[6] & 0x7F) << 21)
                    | ((bytes[7] & 0x7F) << 14)
                    | ((bytes[8] & 0x7F) << 7)
                    | (bytes[9] & 0x7F);
            offset = 10 + tagSize;
        }
        int frameStart = -1;
        for (int i = offset; i < bytes.length - 4; i++) {
            if ((bytes[i] & 0xFF) == 0xFF && (bytes[i + 1] & 0xE0) == 0xE0) {
                frameStart = i;
                break;
            }
        }
        if (frameStart < 0) {
            return null;
        }
        int b1 = bytes[frameStart + 1] & 0xFF;
        int b2 = bytes[frameStart + 2] & 0xFF;
        int versionBits = (b1 >> 3) & 0x03;
        int layerBits = (b1 >> 1) & 0x03;
        int bitrateIndex = (b2 >> 4) & 0x0F;
        int sampleRateIndex = (b2 >> 2) & 0x03;
        if (bitrateIndex == 0 || bitrateIndex == 15 || sampleRateIndex == 3 || layerBits != 1) {
            return null;
        }
        boolean isV1 = versionBits == 3;
        int sampleRate;
        if (isV1) {
            sampleRate = SAMPLE_RATE_V1[sampleRateIndex];
        } else if (versionBits == 2) {
            sampleRate = SAMPLE_RATE_V2[sampleRateIndex];
        } else {
            sampleRate = SAMPLE_RATE_V25[sampleRateIndex];
        }
        int bitrateKbps = isV1 ? BITRATE_V1_L3[bitrateIndex] : BITRATE_V2_L3[bitrateIndex];
        if (bitrateKbps <= 0 || sampleRate <= 0) {
            return null;
        }
        int samplesPerFrame = isV1 ? 1152 : 576;

        int sideInfoLen = isV1 ? 32 : 17;
        int xingPos = frameStart + 4 + sideInfoLen;
        if (xingPos + 16 <= bytes.length) {
            String tag = new String(bytes, xingPos, 4, StandardCharsets.US_ASCII);
            if ("Xing".equals(tag) || "Info".equals(tag)) {
                int flags = (int) readBeUint32(bytes, xingPos + 4);
                if ((flags & 0x01) != 0) {
                    long frameCount = readBeUint32(bytes, xingPos + 8);
                    return (int) (frameCount * samplesPerFrame * 1000L / sampleRate);
                }
            }
        }
        if (truncated) {
            log.warn(Messages.get("log.application_core.media.util.audio_duration_prober.4"));
            return null;
        }
        long audioBytes = (long) bytes.length - frameStart;
        return (int) (audioBytes * 8L / bitrateKbps);
    }

    private static long readBeUint32(byte[] bytes, int pos) {
        return ((bytes[pos] & 0xFFL) << 24)
                | ((bytes[pos + 1] & 0xFFL) << 16)
                | ((bytes[pos + 2] & 0xFFL) << 8)
                | (bytes[pos + 3] & 0xFFL);
    }
}
