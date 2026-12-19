package cn.tolim.righthand.communal.utils;

import cn.hutool.core.util.StrUtil;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Objects;

public final class GatewayUrlUtils {

    private static final String HEART_RELAY_PATH_PREFIX = "/api/v1/upstream/";
    private static final String HTTP_SCHEME = "http";
    private static final String HTTPS_SCHEME = "https";
    private static final int MIN_PORT = 1;
    private static final int MAX_PORT = 65535;

    private GatewayUrlUtils() {}

    public static boolean isBaseGatewayUrl(String baseUrl) {
        if (StrUtil.isBlank(baseUrl)) {
            return false;
        }
        try {
            URI uri = new URI(baseUrl.trim());
            String scheme = StrUtil.nullToEmpty(uri.getScheme()).toLowerCase(Locale.ROOT);
            boolean supportedScheme = Objects.equals(HTTP_SCHEME, scheme) || Objects.equals(HTTPS_SCHEME, scheme);
            String rawPath = uri.getRawPath();
            int port = uri.getPort();
            boolean basePath = StrUtil.isBlank(rawPath) || Objects.equals("/", rawPath) || isHeartRelayPath(rawPath);
            boolean validPort = port < 0 || (port >= MIN_PORT && port <= MAX_PORT);
            return supportedScheme
                    && StrUtil.isNotBlank(uri.getHost())
                    && Objects.isNull(uri.getRawUserInfo())
                    && validPort
                    && basePath
                    && Objects.isNull(uri.getRawQuery())
                    && Objects.isNull(uri.getRawFragment());
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    public static String normalizeBaseGatewayUrl(String baseUrl) {
        String normalized = StrUtil.trimToEmpty(baseUrl);
        if (normalized.endsWith("/")) {
            return normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private static boolean isHeartRelayPath(String rawPath) {
        if (rawPath == null || !rawPath.startsWith(HEART_RELAY_PATH_PREFIX)) return false;
        String routeKey = rawPath.substring(HEART_RELAY_PATH_PREFIX.length());
        return !routeKey.isEmpty() && routeKey.indexOf('/') < 0 && routeKey.matches("[A-Za-z0-9][A-Za-z0-9._:%\\-]*");
    }
}
