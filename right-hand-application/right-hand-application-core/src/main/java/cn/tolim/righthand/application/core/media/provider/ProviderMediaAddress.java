package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import java.net.URI;

public final class ProviderMediaAddress {
    private ProviderMediaAddress() {}

    public static boolean isWebAddress(String value, boolean requireHttps, boolean preflight) {
        if (value == null) return false;
        if (preflight && OssTemplate.isManagedStoragePath(value)) return true;
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme();
            return ("https".equalsIgnoreCase(scheme) || (!requireHttps && "http".equalsIgnoreCase(scheme)))
                    && uri.getHost() != null
                    && uri.getRawUserInfo() == null
                    && uri.getRawFragment() == null;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }
}
