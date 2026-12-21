package cn.tolim.righthand.application.core.discovery.util;

import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class DiscoveryAspectRatioResolver {
    private static final double TOLERANCE = 0.025D;

    private DiscoveryAspectRatioResolver() {}

    public static String resolve(Integer width, Integer height) {
        if (width == null || height == null || width <= 0 || height <= 0) {
            log.warn(Messages.get(
                    "log.application_core.discovery.util.discovery_aspect_ratio_resolver.1", width, height));
            throw new ServiceException(
                    Messages.get("error.application_core.discovery.util.discovery_aspect_ratio_resolver.1"));
        }
        double ratio = (double) width / height;
        String canonical = canonical(ratio);
        if (canonical != null) {
            return canonical;
        }
        int divisor = greatestCommonDivisor(width, height);
        return (width / divisor) + ":" + (height / divisor);
    }

    private static String canonical(double ratio) {
        if (near(ratio, 16D / 9D)) {
            return "16:9";
        }
        if (near(ratio, 9D / 16D)) {
            return "9:16";
        }
        if (near(ratio, 1D)) {
            return "1:1";
        }
        if (near(ratio, 4D / 3D)) {
            return "4:3";
        }
        if (near(ratio, 3D / 4D)) {
            return "3:4";
        }
        if (near(ratio, 21D / 9D)) {
            return "21:9";
        }
        return null;
    }

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) / expected <= TOLERANCE;
    }

    private static int greatestCommonDivisor(int left, int right) {
        int a = Math.abs(left);
        int b = Math.abs(right);
        while (b != 0) {
            int remainder = a % b;
            a = b;
            b = remainder;
        }
        return Math.max(a, 1);
    }
}
