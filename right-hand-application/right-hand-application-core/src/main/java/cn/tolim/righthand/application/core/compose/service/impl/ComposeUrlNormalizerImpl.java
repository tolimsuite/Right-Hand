package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.compose.service.ComposeUrlNormalizer;
import cn.tolim.righthand.application.core.compose.util.MaterialUrlGuard;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.i18n.Messages;
import java.net.URI;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ComposeUrlNormalizerImpl implements ComposeUrlNormalizer {

    private static final int HEAD_TIMEOUT_MS = 5000;

    private static final int HTTP_OK_MIN = 200;

    private static final int HTTP_OK_MAX = 400;

    private static final String DEFAULT_LABEL = "素材";

    private final OssConfigManager ossConfigManager;

    private final OssTemplate ossTemplate;

    private final MediaUrlResolver mediaUrlResolver;

    @Override
    public String normalizeAndValidate(String rawUrl, String materialLabel) {
        String label = StrUtil.blankToDefault(materialLabel, DEFAULT_LABEL);
        if (StrUtil.isBlank(rawUrl)) {
            log.error(Messages.get("log.application_core.compose.service.impl.compose_url_normalizer_impl.1", label));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.compose_url_normalizer_impl.1"));
        }
        String url = rawUrl.trim();
        if (MaterialUrlGuard.isForbidden(url)) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.compose_url_normalizer_impl.2", label, url));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.compose_url_normalizer_impl.2"));
        }
        if (url.startsWith("/")) {
            if (url.startsWith("//")
                    || url.contains("..")
                    || url.contains("\\")
                    || url.contains("?")
                    || url.contains("#")
                    || url.chars().anyMatch(Character::isISOControl)) {
                log.error(Messages.get(
                        "log.application_core.compose.service.impl.compose_url_normalizer_impl.3", label, url));
                throw new RuntimeException(
                        Messages.get("error.application_core.compose.service.impl.compose_url_normalizer_impl.2"));
            }
            return url;
        }
        OssProperties oss = ossConfigManager.getOssProperties();
        if (!inWhitelist(url, oss)) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.compose_url_normalizer_impl.4", label, url));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.compose_url_normalizer_impl.2"));
        }
        if (ossTemplate.isManagedResourceUrl(url)) {
            return url;
        }
        if (!isReachable(url)) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.compose_url_normalizer_impl.5", label, url));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.compose_url_normalizer_impl.2"));
        }
        return mediaUrlResolver.toProviderUrl(url);
    }

    private boolean inWhitelist(String url, OssProperties oss) {
        if (Objects.isNull(oss)) {
            return false;
        }
        String host = extractHost(url);
        if (StrUtil.isBlank(host)) {
            return false;
        }
        if (hostEquals(host, oss.getCdnDomain())
                || hostEquals(host, oss.getCosCdnDomain())
                || hostEquals(host, oss.getLocalDomain())) {
            return true;
        }
        String whitelist = oss.getImageUrlWhitelist();
        if (StrUtil.isNotBlank(whitelist)) {
            String lowerUrl = url.toLowerCase();
            for (String item : whitelist.split(",")) {
                String prefix = stripTrailingSlash(StrUtil.trim(item)).toLowerCase();
                if (StrUtil.isNotBlank(prefix) && lowerUrl.startsWith(prefix)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hostEquals(String host, String domain) {
        if (StrUtil.isBlank(domain)) {
            return false;
        }
        String domainHost = extractHost(domain);
        return StrUtil.isNotBlank(domainHost) && domainHost.equalsIgnoreCase(host);
    }

    protected boolean isReachable(String url) {
        try (HttpResponse response =
                HttpRequest.head(url).timeout(HEAD_TIMEOUT_MS).execute()) {
            int status = response.getStatus();
            return status >= HTTP_OK_MIN && status < HTTP_OK_MAX;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.compose.service.impl.compose_url_normalizer_impl.6", url), e);
            return false;
        }
    }

    private String extractHost(String url) {
        try {
            String fixed = url.contains("://") ? url : "https://" + url;
            return URI.create(fixed).getHost();
        } catch (Exception e) {
            return "";
        }
    }

    private String stripTrailingSlash(String value) {
        String v = value.trim();
        while (v.endsWith("/")) {
            v = v.substring(0, v.length() - 1);
        }
        return v;
    }
}
