package cn.tolim.righthand.communal.integration.oss.util;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MediaUrlResolver {
    private static final String LOCAL_PREFIX = "/profile";

    private static final String UPLOAD_MODE_LOCAL = "local";

    private static final String UPLOAD_MODE_COS = "cos";

    private final OssConfigManager ossConfigManager;

    public String toFullUrl(String path) {
        if (StrUtil.isBlank(path)) {
            return path;
        }
        String lower = path.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return resolveStorageAccessUrl(path);
        }
        if (path.startsWith("/brand-icons/") || path.startsWith("/default-avatars/")) {
            return path;
        }
        OssProperties properties = ossConfigManager.getOssProperties();
        if (path.startsWith(LOCAL_PREFIX)) {
            String localDomain = Objects.isNull(properties) ? null : properties.getLocalDomain();
            if (StrUtil.isBlank(localDomain)) {
                return path;
            }
            return stripTrailingSlash(localDomain) + path;
        }
        if (path.startsWith("/")) {
            String cdnDomain = Objects.isNull(properties) ? null : properties.getEffectiveCdnDomain();
            if (StrUtil.isBlank(cdnDomain)) {
                return path;
            }
            return resolveStorageAccessUrl(stripTrailingSlash(cdnDomain) + path);
        }
        String cdnDomain = Objects.isNull(properties) ? null : properties.getEffectiveCdnDomain();
        if (StrUtil.isBlank(cdnDomain)) {
            return "/" + path;
        }
        return resolveStorageAccessUrl(stripTrailingSlash(cdnDomain) + "/" + path);
    }

    private String resolveStorageAccessUrl(String fullUrl) {
        OssProperties p = ossConfigManager.getOssProperties();
        if (p == null
                || !"qiniu".equalsIgnoreCase(p.getUploadMode())
                || StrUtil.isBlank(p.getEffectiveResourceAccessDomain())) return fullUrl;
        try {
            URI domain = URI.create(p.getEffectiveResourceAccessDomain());
            URI resource = URI.create(fullUrl);
            if (!Objects.equals(domain.getHost(), resource.getHost())
                    || !Objects.equals(domain.getScheme(), resource.getScheme())
                    || domain.getPort() != resource.getPort()
                    || resource.getUserInfo() != null
                    || StrUtil.isBlank(resource.getPath())
                    || "/".equals(resource.getPath())) return fullUrl;
            String signed = cn.tolim.righthand.communal.integration.oss.core.QiniuS3ResourceUrlSigner.signIfSupported(
                    p.getEffectiveResourceAccessDomain(),
                    resource.getPath().substring(1),
                    p.getQiniuAccessKey(),
                    p.getQiniuSecretKey(),
                    3600);
            return signed == null ? fullUrl : signed;
        } catch (IllegalArgumentException exception) {
            return fullUrl;
        }
    }

    public List<String> toFullUrls(List<String> paths) {
        if (CollectionUtil.isEmpty(paths)) {
            return paths;
        }
        return paths.stream().map(this::toFullUrl).collect(Collectors.toList());
    }

    private String stripTrailingSlash(String domain) {
        return domain.endsWith("/") ? domain.substring(0, domain.length() - 1) : domain;
    }

    public boolean isSiteImageUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return false;
        }
        for (int i = 0; i < url.length(); i++) {
            if (Character.isWhitespace(url.charAt(i))) {
                return false;
            }
        }
        String lower = url.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return matchesConfiguredDomain(url);
        }
        return url.startsWith("/") && !url.startsWith("//") && !url.startsWith("/\\") && !url.contains("..");
    }

    public boolean isSiteMediaUrl(String url) {
        if (StrUtil.isBlank(url) || url.chars().anyMatch(Character::isWhitespace)) return false;
        String lower = url.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            OssProperties properties = ossConfigManager.getOssProperties();
            if (properties == null) return false;
            String domain = UPLOAD_MODE_LOCAL.equalsIgnoreCase(properties.getUploadMode())
                    ? properties.getLocalDomain()
                    : properties.getEffectiveCdnDomain();
            return matchesTrustedPrefix(url, domain);
        }
        return url.startsWith("/") && !url.startsWith("//") && !url.startsWith("/\\") && !url.contains("..");
    }

    private boolean matchesConfiguredDomain(String url) {
        OssProperties properties = ossConfigManager.getOssProperties();
        if (Objects.isNull(properties)) {
            return false;
        }
        String siteDomain = UPLOAD_MODE_LOCAL.equalsIgnoreCase(properties.getUploadMode())
                ? properties.getLocalDomain()
                : properties.getEffectiveCdnDomain();
        if (matchesTrustedPrefix(url, siteDomain)) {
            return true;
        }
        return matchesWhitelist(url, properties.getImageUrlWhitelist());
    }

    private boolean matchesWhitelist(String url, String whitelist) {
        if (StrUtil.isBlank(whitelist)) {
            return false;
        }
        for (String entry : whitelist.split(",")) {
            String prefix = stripTrailingSlash(StrUtil.trim(entry));
            if (matchesTrustedPrefix(url, prefix)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesTrustedPrefix(String value, String configured) {
        if (StrUtil.isBlank(value) || StrUtil.isBlank(configured)) return false;
        try {
            URI actual = URI.create(value).normalize();
            URI trusted = URI.create(configured.trim()).normalize();
            if (actual.getHost() == null
                    || trusted.getHost() == null
                    || actual.getUserInfo() != null
                    || actual.getScheme() == null
                    || !actual.getScheme().equalsIgnoreCase(trusted.getScheme())
                    || !("http".equalsIgnoreCase(actual.getScheme()) || "https".equalsIgnoreCase(actual.getScheme()))
                    || !actual.getHost().equalsIgnoreCase(trusted.getHost())) return false;
            int actualPort = actual.getPort() >= 0
                    ? actual.getPort()
                    : ("https".equalsIgnoreCase(actual.getScheme()) ? 443 : 80);
            int trustedPort = trusted.getPort() >= 0
                    ? trusted.getPort()
                    : ("https".equalsIgnoreCase(trusted.getScheme()) ? 443 : 80);
            if (actualPort != trustedPort) return false;
            String prefix = StrUtil.blankToDefault(trusted.getPath(), "").replaceAll("/+$", "");
            String path = StrUtil.blankToDefault(actual.getPath(), "");
            return prefix.isEmpty() || path.equals(prefix) || path.startsWith(prefix + "/");
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public String toRelativePath(String url) {
        if (StrUtil.isBlank(url)) {
            return url;
        }
        String lower = url.toLowerCase();
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return url;
        }
        OssProperties properties = ossConfigManager.getOssProperties();
        if (Objects.isNull(properties)) {
            return url;
        }
        String cdnDomain = StrUtil.isBlank(properties.getEffectiveCdnDomain())
                ? null
                : stripTrailingSlash(properties.getEffectiveCdnDomain());
        if (StrUtil.isNotBlank(cdnDomain) && url.startsWith(cdnDomain)) {
            String rest = url.substring(cdnDomain.length());
            return rest.startsWith("/") ? rest : "/" + rest;
        }
        String localDomain =
                StrUtil.isBlank(properties.getLocalDomain()) ? null : stripTrailingSlash(properties.getLocalDomain());
        if (StrUtil.isNotBlank(localDomain) && url.startsWith(localDomain)) {
            String rest = url.substring(localDomain.length());
            return rest.startsWith("/") ? rest : "/" + rest;
        }
        return url;
    }

    public String toProviderUrl(String fullUrl) {
        if (StrUtil.isBlank(fullUrl)) {
            return fullUrl;
        }
        String lower = fullUrl.toLowerCase();
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return fullUrl;
        }
        OssProperties properties = ossConfigManager.getOssProperties();
        if (Objects.isNull(properties)) {
            return fullUrl;
        }
        if (!UPLOAD_MODE_COS.equalsIgnoreCase(properties.getUploadMode())) {
            return fullUrl;
        }
        String cosEndpoint = properties.getCosCdnDomain();
        String cdnDomain = properties.getCdnDomain();
        if (StrUtil.isBlank(cosEndpoint) || StrUtil.isBlank(cdnDomain)) {
            return fullUrl;
        }
        String urlHost = extractHost(fullUrl);
        String cdnHost = extractHost(cdnDomain);
        if (StrUtil.isBlank(urlHost) || StrUtil.isBlank(cdnHost) || !urlHost.equalsIgnoreCase(cdnHost)) {
            return fullUrl;
        }
        String pathAndQuery = extractPathAndQuery(fullUrl);
        String base = cosEndpoint.contains("://") ? cosEndpoint : "https://" + cosEndpoint;
        return stripTrailingSlash(base) + pathAndQuery;
    }

    private String extractHost(String url) {
        try {
            String fixed = url.contains("://") ? url : "https://" + url;
            return URI.create(fixed).getHost();
        } catch (Exception e) {
            return "";
        }
    }

    private String extractPathAndQuery(String url) {
        try {
            URI uri = URI.create(url);
            String path = StrUtil.isBlank(uri.getRawPath()) ? "/" : uri.getRawPath();
            String query = uri.getRawQuery();
            return StrUtil.isBlank(query) ? path : path + "?" + query;
        } catch (Exception e) {
            return "/";
        }
    }
}
