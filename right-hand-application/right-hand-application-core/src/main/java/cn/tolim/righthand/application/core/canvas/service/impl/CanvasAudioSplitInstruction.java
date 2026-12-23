package cn.tolim.righthand.application.core.canvas.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the human readable custom audio split instructions accepted by the canvas audio toolbar.
 * Only deterministic time-range instructions are supported; unknown instructions fail explicitly.
 */
public final class CanvasAudioSplitInstruction {
    public static final int MAX_OUTPUTS = 16;
    private static final double MIN_SEGMENT_SECONDS = 0.05;
    private static final double DURATION_TOLERANCE = 0.06;

    private static final Pattern RANGE = Pattern.compile(
            "(\\d{1,2}:\\d{1,2}(?:\\.\\d+)?|\\d+(?:\\.\\d+)?)\\s*(?:秒钟?|s)?\\s*(?:-|–|—|−|~|～|到|至)\\s*(\\d{1,2}:\\d{1,2}(?:\\.\\d+)?|\\d+(?:\\.\\d+)?)\\s*(?:秒钟?|s)?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME = Pattern.compile("(\\d{1,2}):(\\d{1,2}(?:\\.\\d+)?)|(\\d+(?:\\.\\d+)?)");
    private static final Pattern EVERY = Pattern.compile(
            "每\\s*(\\d+(?:\\.\\d+)?|\\d{1,2}:\\d{1,2}(?:\\.\\d+)?)\\s*(?:秒钟?|s)\\s*(?:切开|切分|分割|切一次|分段)");
    private static final Pattern EVERY_WITHOUT_UNIT =
            Pattern.compile("每\\s*(\\d{1,2}:\\d{1,2}(?:\\.\\d+)?)\\s*(?:切开|切分|分割|切一次|分段)");

    private CanvasAudioSplitInstruction() {}

    public record Range(double startSeconds, double endSeconds) {}

    public static List<Range> parse(String instruction, double durationSeconds) {
        if (StrUtil.isBlank(instruction) || instruction.trim().length() > 2000) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_split_instruction.1"));
        }
        if (!Double.isFinite(durationSeconds) || durationSeconds < MIN_SEGMENT_SECONDS) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_split_instruction.3"));
        }
        String text = Normalizer.normalize(instruction, Normalizer.Form.NFKC).trim();
        String lower = text.toLowerCase(Locale.ROOT);
        boolean delete = containsAny(lower, "删除", "删掉", "去掉", "去除", "移除", "不要");
        boolean extract = containsAny(lower, "截取", "截出", "裁剪", "剪取", "切出", "提取", "保留", "只留", "只要");
        boolean split = containsAny(lower, "切开", "切分", "分割", "拆分", "分段");

        List<Range> ranges = matchRanges(text);
        if (delete) {
            if (ranges.isEmpty()) throw unrecognized();
            List<Range> valid = validate(ranges, durationSeconds);
            return complement(merge(valid), durationSeconds);
        }
        if (extract) {
            if (ranges.isEmpty()) throw unrecognized();
            List<Range> valid = validate(ranges, durationSeconds);
            requireCount(valid.size());
            return valid;
        }
        if (split) {
            Matcher every = EVERY.matcher(text);
            if (!every.find()) every = EVERY_WITHOUT_UNIT.matcher(text);
            if (every.find(0)) {
                double step = parseTime(every.group(1));
                if (!Double.isFinite(step) || step < MIN_SEGMENT_SECONDS) throw unrecognized();
                List<Range> pieces = new ArrayList<>();
                double start = 0;
                while (start + MIN_SEGMENT_SECONDS <= durationSeconds + DURATION_TOLERANCE) {
                    double end = Math.min(durationSeconds, start + step);
                    if (end - start >= MIN_SEGMENT_SECONDS) pieces.add(new Range(start, end));
                    start += step;
                }
                requireCount(pieces.size());
                if (pieces.isEmpty()) throw unrecognized();
                return pieces;
            }
            List<Double> points = new ArrayList<>();
            Matcher time = TIME.matcher(text);
            while (time.find()) points.add(matcherTime(time));
            if (points.isEmpty()) throw unrecognized();
            List<Double> sorted = new ArrayList<>(new LinkedHashSet<>(points));
            sorted.sort(Comparator.naturalOrder());
            List<Range> pieces = new ArrayList<>();
            double start = 0;
            for (double point : sorted) {
                if (!Double.isFinite(point) || point <= 0 || point >= durationSeconds) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_audio_split_instruction.3"));
                }
                if (point - start >= MIN_SEGMENT_SECONDS) pieces.add(new Range(start, point));
                start = point;
            }
            if (durationSeconds - start >= MIN_SEGMENT_SECONDS) pieces.add(new Range(start, durationSeconds));
            requireCount(pieces.size());
            if (pieces.isEmpty()) throw unrecognized();
            return pieces;
        }
        throw unrecognized();
    }

    private static List<Range> matchRanges(String text) {
        List<Range> ranges = new ArrayList<>();
        Matcher matcher = RANGE.matcher(text);
        while (matcher.find()) {
            double start = parseTime(matcher.group(1));
            double end = parseTime(matcher.group(2));
            if (Double.isFinite(start) && Double.isFinite(end)) ranges.add(new Range(start, end));
        }
        return ranges;
    }

    private static List<Range> validate(List<Range> ranges, double durationSeconds) {
        List<Range> result = new ArrayList<>();
        for (Range range : ranges) {
            double start = range.startSeconds();
            double end = range.endSeconds();
            if (!Double.isFinite(start) || !Double.isFinite(end) || start < 0 || end <= start) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_audio_split_instruction.4"));
            }
            if (start > durationSeconds || end > durationSeconds + DURATION_TOLERANCE) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_audio_split_instruction.3"));
            }
            end = Math.min(end, durationSeconds);
            if (end - start < MIN_SEGMENT_SECONDS) {
                throw new ServiceException(
                        Messages.get("error.application_core.canvas.service.impl.canvas_audio_split_instruction.4"));
            }
            result.add(new Range(start, end));
        }
        return result;
    }

    private static List<Range> merge(List<Range> ranges) {
        List<Range> sorted = new ArrayList<>(ranges);
        sorted.sort(Comparator.comparingDouble(Range::startSeconds));
        List<Range> merged = new ArrayList<>();
        for (Range range : sorted) {
            if (merged.isEmpty()
                    || range.startSeconds() > merged.get(merged.size() - 1).endSeconds() + 1e-6) {
                merged.add(range);
            } else {
                Range previous = merged.remove(merged.size() - 1);
                merged.add(new Range(previous.startSeconds(), Math.max(previous.endSeconds(), range.endSeconds())));
            }
        }
        return merged;
    }

    private static List<Range> complement(List<Range> ranges, double durationSeconds) {
        List<Range> result = new ArrayList<>();
        double cursor = 0;
        for (Range range : ranges) {
            if (range.startSeconds() - cursor >= MIN_SEGMENT_SECONDS)
                result.add(new Range(cursor, range.startSeconds()));
            cursor = Math.max(cursor, range.endSeconds());
        }
        if (durationSeconds - cursor >= MIN_SEGMENT_SECONDS) result.add(new Range(cursor, durationSeconds));
        if (result.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_split_instruction.4"));
        }
        requireCount(result.size());
        return result;
    }

    private static void requireCount(int count) {
        if (count < 1 || count > MAX_OUTPUTS) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_split_instruction.5"));
        }
    }

    private static double matcherTime(Matcher matcher) {
        if (matcher.group(1) != null) {
            return Integer.parseInt(matcher.group(1)) * 60d + Double.parseDouble(matcher.group(2));
        }
        return Double.parseDouble(matcher.group(3));
    }

    private static double parseTime(String token) {
        String value = token.trim();
        int colon = value.indexOf(':');
        if (colon > 0) {
            try {
                return Integer.parseInt(value.substring(0, colon)) * 60d
                        + Double.parseDouble(value.substring(colon + 1));
            } catch (NumberFormatException error) {
                return Double.NaN;
            }
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException error) {
            return Double.NaN;
        }
    }

    private static boolean containsAny(String text, String... needles) {
        for (String needle : needles) if (text.contains(needle)) return true;
        return false;
    }

    private static ServiceException unrecognized() {
        return new ServiceException(
                Messages.get("error.application_core.canvas.service.impl.canvas_audio_split_instruction.2"));
    }
}
