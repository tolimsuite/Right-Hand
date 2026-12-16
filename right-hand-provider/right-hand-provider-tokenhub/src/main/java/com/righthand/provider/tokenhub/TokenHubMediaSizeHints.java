package com.righthand.provider.tokenhub;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.util.StringUtils;

final class TokenHubMediaSizeHints {
    private static final Pattern DURATION_SECONDS =
            Pattern.compile("^(\\d{1,3})(?:s|sec|secs|second|seconds|秒)$");
    private static final Pattern DURATION_VALUE = Pattern.compile("^(?:duration|seconds?)[=:_-](\\d{1,3})$");
    private static final Pattern DIMENSIONS = Pattern.compile("^(\\d{2,5})[x×](\\d{2,5})$");
    private static final Pattern RATIO = Pattern.compile("^(\\d{1,5}):(\\d{1,5})$");
    private static final Pattern RESOLUTION = Pattern.compile("^(\\d{3,4})p$");

    private final Integer durationSeconds;
    private final String aspectRatio;
    private final Integer resolutionHeight;

    private TokenHubMediaSizeHints(Integer durationSeconds, String aspectRatio, Integer resolutionHeight) {
        this.durationSeconds = durationSeconds;
        this.aspectRatio = aspectRatio;
        this.resolutionHeight = resolutionHeight;
    }

    static TokenHubMediaSizeHints parse(String size) {
        Integer durationSeconds = null;
        String explicitRatio = null;
        String dimensionRatio = null;
        Integer resolutionHeight = null;
        if (StringUtils.hasText(size)) {
            for (String rawToken : size.trim().split("[\\s,;/|]+")) {
                if (rawToken.isEmpty()) {
                    continue;
                }
                String token = rawToken.toLowerCase(Locale.ROOT);
                Matcher matcher = DURATION_SECONDS.matcher(token);
                if (matcher.matches()) {
                    durationSeconds = Integer.valueOf(matcher.group(1));
                    continue;
                }
                matcher = DURATION_VALUE.matcher(token);
                if (matcher.matches()) {
                    durationSeconds = Integer.valueOf(matcher.group(1));
                    continue;
                }
                matcher = DIMENSIONS.matcher(token);
                if (matcher.matches()) {
                    int width = Integer.parseInt(matcher.group(1));
                    int height = Integer.parseInt(matcher.group(2));
                    if (width > 0 && height > 0) {
                        dimensionRatio = simplifyRatio(width, height);
                        resolutionHeight = Math.min(width, height);
                    }
                    continue;
                }
                matcher = RATIO.matcher(token);
                if (matcher.matches()) {
                    int width = Integer.parseInt(matcher.group(1));
                    int height = Integer.parseInt(matcher.group(2));
                    if (width > 0 && height > 0) {
                        explicitRatio = width + ":" + height;
                    }
                    continue;
                }
                matcher = RESOLUTION.matcher(token);
                if (matcher.matches()) {
                    resolutionHeight = Integer.valueOf(matcher.group(1));
                    continue;
                }
                if ("adaptive".equals(token)) {
                    explicitRatio = "adaptive";
                }
            }
        }
        return new TokenHubMediaSizeHints(
                durationSeconds,
                explicitRatio == null ? dimensionRatio : explicitRatio,
                resolutionHeight);
    }

    Integer durationSeconds() {
        return durationSeconds;
    }

    String aspectRatio() {
        return aspectRatio;
    }

    Integer resolutionHeight() {
        return resolutionHeight;
    }

    private static String simplifyRatio(int width, int height) {
        int divisor = gcd(width, height);
        return (width / divisor) + ":" + (height / divisor);
    }

    private static int gcd(int first, int second) {
        int left = first;
        int right = second;
        while (right != 0) {
            int remainder = left % right;
            left = right;
            right = remainder;
        }
        return left;
    }
}
