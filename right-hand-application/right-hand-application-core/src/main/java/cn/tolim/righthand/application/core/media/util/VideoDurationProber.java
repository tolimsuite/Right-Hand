package cn.tolim.righthand.application.core.media.util;

import cn.tolim.righthand.support.i18n.Messages;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class VideoDurationProber {

    private static final int MIN_PARSE_BYTES = 64;

    private static final String BOX_MOOV = "moov";

    private static final String BOX_MVHD = "mvhd";

    private static final int BOX_HEADER_BYTES = 8;

    private static final int LARGE_BOX_HEADER_BYTES = 16;

    private static final long BOX_SIZE_LARGE_FLAG = 1L;

    private static final long BOX_SIZE_TO_EOF = 0L;

    private static final int MVHD_VERSION_64BIT = 1;

    private static final long DURATION_UNKNOWN_32 = 0xFFFFFFFFL;

    private static final int MS_PER_SECOND = 1000;

    private VideoDurationProber() {}

    public static Integer probeDurationMs(byte[] bytes) {
        if (Objects.isNull(bytes) || bytes.length < MIN_PARSE_BYTES) {
            return null;
        }
        try {
            int[] moov = locateBox(bytes, 0, bytes.length, BOX_MOOV);
            if (Objects.isNull(moov)) {
                return null;
            }
            int[] mvhd = locateBox(bytes, moov[0], moov[1], BOX_MVHD);
            if (Objects.isNull(mvhd)) {
                return null;
            }
            return parseMvhdDurationMs(bytes, mvhd[0], mvhd[1]);
        } catch (Exception ex) {
            log.warn(Messages.get("log.application_core.media.util.video_duration_prober.1", ex.getMessage()));
            return null;
        }
    }

    private static int[] locateBox(byte[] bytes, int start, int end, String type) {
        int cursor = start;
        while (cursor + BOX_HEADER_BYTES <= end) {
            long size = readUInt32(bytes, cursor);
            String boxType = new String(bytes, cursor + 4, 4, StandardCharsets.US_ASCII);
            int headerBytes = BOX_HEADER_BYTES;
            if (size == BOX_SIZE_LARGE_FLAG) {
                if (cursor + LARGE_BOX_HEADER_BYTES > end) {
                    return null;
                }
                size = readUInt64(bytes, cursor + BOX_HEADER_BYTES);
                headerBytes = LARGE_BOX_HEADER_BYTES;
            } else if (size == BOX_SIZE_TO_EOF) {
                size = (long) end - cursor;
            }
            if (size < headerBytes || cursor + size > end) {
                return null;
            }
            if (type.equals(boxType)) {
                return new int[] {cursor + headerBytes, (int) (cursor + size)};
            }
            cursor += (int) size;
        }
        return null;
    }

    private static Integer parseMvhdDurationMs(byte[] bytes, int contentStart, int contentEnd) {
        int version = bytes[contentStart] & 0xFF;
        int timescaleOffset = version == MVHD_VERSION_64BIT ? contentStart + 20 : contentStart + 12;
        int durationOffset = version == MVHD_VERSION_64BIT ? contentStart + 24 : contentStart + 16;
        int durationBytes = version == MVHD_VERSION_64BIT ? 8 : 4;
        if (durationOffset + durationBytes > contentEnd) {
            return null;
        }
        long timescale = readUInt32(bytes, timescaleOffset);
        long duration =
                version == MVHD_VERSION_64BIT ? readUInt64(bytes, durationOffset) : readUInt32(bytes, durationOffset);
        if (timescale <= 0
                || duration <= 0
                || duration == DURATION_UNKNOWN_32
                || duration > Long.MAX_VALUE / MS_PER_SECOND) {
            return null;
        }
        long durationMs = duration * MS_PER_SECOND / timescale;
        if (durationMs <= 0 || durationMs > Integer.MAX_VALUE) {
            return null;
        }
        return (int) durationMs;
    }

    private static long readUInt32(byte[] bytes, int offset) {
        return ((long) (bytes[offset] & 0xFF) << 24)
                | ((long) (bytes[offset + 1] & 0xFF) << 16)
                | ((long) (bytes[offset + 2] & 0xFF) << 8)
                | (bytes[offset + 3] & 0xFF);
    }

    private static long readUInt64(byte[] bytes, int offset) {
        long value = 0L;
        for (int i = 0; i < 8; i++) {
            value = (value << 8) | (bytes[offset + i] & 0xFF);
        }
        return value;
    }
}
