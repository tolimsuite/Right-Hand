package cn.tolim.righthand.application.core.media.util;

import cn.tolim.righthand.support.i18n.Messages;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class WavAudioSupport {

    public static final String FORMAT_WAV = "wav";

    private static final int CANONICAL_HEADER_BYTES = 44;

    private static final int RIFF_TRAILING_BASE = CANONICAL_HEADER_BYTES - 8;

    private static final int RIFF_BODY_OFFSET = 12;

    private static final int CHUNK_HEADER_BYTES = 8;

    private static final int CHUNK_ID_BYTES = 4;

    private static final int WAVE_ID_OFFSET = 8;

    private static final int UINT16_BYTES = 2;

    private static final int UINT32_BYTES = 4;

    private static final int FMT_CHUNK_BYTES = 16;

    private static final int FORMAT_PCM = 1;

    private static final int MIN_BITS_PER_SAMPLE = 16;

    private static final int BITS_PER_BYTE = 8;

    private static final int MS_PER_SECOND = 1000;

    private static final String RIFF_ID = "RIFF";

    private static final String WAVE_ID = "WAVE";

    private static final String CHUNK_FMT = "fmt ";

    private static final String CHUNK_DATA = "data";

    private static final int FMT_OFFSET_ENCODING = 0;

    private static final int FMT_OFFSET_CHANNELS = 2;

    private static final int FMT_OFFSET_SAMPLE_RATE = 4;

    private static final int FMT_OFFSET_BYTE_RATE = 8;

    private static final int FMT_OFFSET_BITS_PER_SAMPLE = 14;

    private WavAudioSupport() {}

    public static boolean isWav(byte[] bytes) {
        if (Objects.isNull(bytes) || bytes.length < CANONICAL_HEADER_BYTES) {
            return false;
        }
        return RIFF_ID.equals(readAscii(bytes, 0)) && WAVE_ID.equals(readAscii(bytes, WAVE_ID_OFFSET));
    }

    public static byte[] fromPcm(byte[] pcm, int sampleRate, int channels, int bitsPerSample) {
        if (Objects.isNull(pcm) || pcm.length == 0 || !isSupportedFormat(sampleRate, channels, bitsPerSample)) {
            log.warn(Messages.get(
                    "log.application_core.media.util.wav_audio_support.1", sampleRate, channels, bitsPerSample));
            return null;
        }
        int blockAlign = blockAlign(channels, bitsPerSample);
        byte[] wav = new byte[CANONICAL_HEADER_BYTES + pcm.length];
        int pos = writeAscii(wav, 0, RIFF_ID);
        pos = writeLeUint32(wav, pos, RIFF_TRAILING_BASE + (long) pcm.length);
        pos = writeAscii(wav, pos, WAVE_ID);
        pos = writeAscii(wav, pos, CHUNK_FMT);
        pos = writeLeUint32(wav, pos, FMT_CHUNK_BYTES);
        pos = writeLeUint16(wav, pos, FORMAT_PCM);
        pos = writeLeUint16(wav, pos, channels);
        pos = writeLeUint32(wav, pos, sampleRate);
        pos = writeLeUint32(wav, pos, (long) sampleRate * blockAlign);
        pos = writeLeUint16(wav, pos, blockAlign);
        pos = writeLeUint16(wav, pos, bitsPerSample);
        pos = writeAscii(wav, pos, CHUNK_DATA);
        pos = writeLeUint32(wav, pos, pcm.length);
        System.arraycopy(pcm, 0, wav, pos, pcm.length);
        return wav;
    }

    public static Integer durationMs(byte[] wav) {
        WavLayout layout = parseLayout(wav);
        if (Objects.isNull(layout) || layout.byteRate() <= 0) {
            return null;
        }
        return (int) (layout.declaredDataSize() * MS_PER_SECOND / layout.byteRate());
    }

    public static byte[] padWithSilence(byte[] wav, int targetDurationMs, int maxResultBytes) {
        if (targetDurationMs <= 0 || maxResultBytes <= 0) {
            return null;
        }
        WavLayout layout = parseLayout(wav);
        if (Objects.isNull(layout)
                || layout.encoding() != FORMAT_PCM
                || !isSupportedFormat(layout.sampleRate(), layout.channels(), layout.bitsPerSample())) {
            log.warn(Messages.get("log.application_core.media.util.wav_audio_support.2"));
            return null;
        }
        int dataSize = (int) Math.min(layout.declaredDataSize(), (long) wav.length - layout.dataOffset());
        if (dataSize <= 0) {
            return null;
        }
        int blockAlign = blockAlign(layout.channels(), layout.bitsPerSample());
        int byteRate = layout.sampleRate() * blockAlign;
        long currentMs = (long) dataSize * MS_PER_SECOND / byteRate;
        if (currentMs >= targetDurationMs) {
            return null;
        }
        long padBytes = (targetDurationMs - currentMs) * byteRate / MS_PER_SECOND;
        padBytes -= padBytes % blockAlign;
        if (padBytes <= 0) {
            return null;
        }
        long total = (long) CANONICAL_HEADER_BYTES + dataSize + padBytes;
        if (total > maxResultBytes) {
            log.warn(Messages.get("log.application_core.media.util.wav_audio_support.3", total, maxResultBytes));
            return null;
        }
        byte[] data = new byte[(int) (dataSize + padBytes)];
        System.arraycopy(wav, layout.dataOffset(), data, 0, dataSize);
        return fromPcm(data, layout.sampleRate(), layout.channels(), layout.bitsPerSample());
    }

    private static WavLayout parseLayout(byte[] wav) {
        if (!isWav(wav)) {
            return null;
        }
        long pos = RIFF_BODY_OFFSET;
        int encoding = 0;
        int channels = 0;
        int sampleRate = 0;
        int byteRate = 0;
        int bitsPerSample = 0;
        while (pos + CHUNK_HEADER_BYTES <= wav.length) {
            int offset = (int) pos;
            String chunkId = readAscii(wav, offset);
            long chunkSize = readLeUint32(wav, offset + CHUNK_ID_BYTES);
            int body = offset + CHUNK_HEADER_BYTES;
            if (CHUNK_FMT.equals(chunkId) && body + FMT_CHUNK_BYTES <= wav.length) {
                encoding = readLeUint16(wav, body + FMT_OFFSET_ENCODING);
                channels = readLeUint16(wav, body + FMT_OFFSET_CHANNELS);
                sampleRate = (int) readLeUint32(wav, body + FMT_OFFSET_SAMPLE_RATE);
                byteRate = (int) readLeUint32(wav, body + FMT_OFFSET_BYTE_RATE);
                bitsPerSample = readLeUint16(wav, body + FMT_OFFSET_BITS_PER_SAMPLE);
            } else if (CHUNK_DATA.equals(chunkId)) {
                return new WavLayout(body, chunkSize, encoding, channels, sampleRate, byteRate, bitsPerSample);
            }
            long next = pos + CHUNK_HEADER_BYTES + chunkSize + (chunkSize % 2);
            if (next <= pos || next > wav.length) {
                return null;
            }
            pos = next;
        }
        return null;
    }

    private static boolean isSupportedFormat(int sampleRate, int channels, int bitsPerSample) {
        return sampleRate > 0
                && channels > 0
                && bitsPerSample >= MIN_BITS_PER_SAMPLE
                && bitsPerSample % BITS_PER_BYTE == 0;
    }

    private static int blockAlign(int channels, int bitsPerSample) {
        return channels * bitsPerSample / BITS_PER_BYTE;
    }

    private record WavLayout(
            int dataOffset,
            long declaredDataSize,
            int encoding,
            int channels,
            int sampleRate,
            int byteRate,
            int bitsPerSample) {}

    private static String readAscii(byte[] bytes, int pos) {
        return new String(bytes, pos, CHUNK_ID_BYTES, StandardCharsets.US_ASCII);
    }

    private static int readLeUint16(byte[] bytes, int pos) {
        return (bytes[pos] & 0xFF) | ((bytes[pos + 1] & 0xFF) << 8);
    }

    private static long readLeUint32(byte[] bytes, int pos) {
        return (bytes[pos] & 0xFFL)
                | ((bytes[pos + 1] & 0xFFL) << 8)
                | ((bytes[pos + 2] & 0xFFL) << 16)
                | ((bytes[pos + 3] & 0xFFL) << 24);
    }

    private static int writeAscii(byte[] bytes, int pos, String value) {
        byte[] raw = value.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(raw, 0, bytes, pos, raw.length);
        return pos + raw.length;
    }

    private static int writeLeUint16(byte[] bytes, int pos, int value) {
        bytes[pos] = (byte) (value & 0xFF);
        bytes[pos + 1] = (byte) ((value >> 8) & 0xFF);
        return pos + UINT16_BYTES;
    }

    private static int writeLeUint32(byte[] bytes, int pos, long value) {
        bytes[pos] = (byte) (value & 0xFFL);
        bytes[pos + 1] = (byte) ((value >> 8) & 0xFFL);
        bytes[pos + 2] = (byte) ((value >> 16) & 0xFFL);
        bytes[pos + 3] = (byte) ((value >> 24) & 0xFFL);
        return pos + UINT32_BYTES;
    }
}
