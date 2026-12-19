package cn.tolim.righthand.communal.moderation.fetch;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.moderation.config.ImageModerationConfigManager;
import cn.tolim.righthand.communal.moderation.exception.ImageModerationException;
import cn.tolim.righthand.communal.moderation.properties.ImageModerationProperties;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Objects;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ImageBytesFetcher {
    private static final int MAX_BYTES = 10 * 1024 * 1024;

    private static final int CONNECT_TIMEOUT_MS = 3000;

    private static final int READ_TIMEOUT_MS = 5000;

    private final OssConfigManager ossConfigManager;

    private final ImageModerationConfigManager imageModerationConfigManager;

    @Data
    public static class FetchOutcome {
        private boolean useUrl;

        private String url;

        private byte[] bytes;

        public static FetchOutcome ofUrl(String url) {
            FetchOutcome outcome = new FetchOutcome();
            outcome.setUseUrl(true);
            outcome.setUrl(url);
            return outcome;
        }

        public static FetchOutcome ofBytes(byte[] bytes) {
            FetchOutcome outcome = new FetchOutcome();
            outcome.setUseUrl(false);
            outcome.setBytes(bytes);
            return outcome;
        }
    }

    public FetchOutcome resolve(String fileUrl) {
        if (StrUtil.isBlank(fileUrl)) {
            log.error("图片字节获取失败：fileUrl 为空");
            throw new ImageModerationException("图片地址为空");
        }

        OssProperties oss = ossConfigManager.getOssProperties();
        String mode = Objects.isNull(oss) ? "oss" : oss.getUploadMode();

        if ("cos".equalsIgnoreCase(mode) && isPrioritizeFileUrl()) {
            return FetchOutcome.ofUrl(fileUrl);
        }

        if ("cos".equalsIgnoreCase(mode)) {
            byte[] bytes = cosInternalGet(fileUrl, oss);
            return FetchOutcome.ofBytes(bytes);
        }

        if ("oss".equalsIgnoreCase(mode)) {
            byte[] bytes = ossInternalGet(fileUrl, oss);
            return FetchOutcome.ofBytes(bytes);
        }

        if ("local".equalsIgnoreCase(mode)) {
            byte[] bytes = readLocalFile(fileUrl, oss);
            return FetchOutcome.ofBytes(bytes);
        }

        return FetchOutcome.ofBytes(publicGet(fileUrl));
    }

    private boolean isPrioritizeFileUrl() {
        ImageModerationProperties props = imageModerationConfigManager.getProperties();
        return Objects.nonNull(props) && props.isPrioritizeFileUrl();
    }

    private byte[] cosInternalGet(String fileUrl, OssProperties oss) {
        String region = Objects.isNull(oss) ? null : oss.getCosRegion();
        if (StrUtil.isNotBlank(region)) {
            String internalHost = "cos-internal." + region + ".myqcloud.com";
            String internalUrl = replaceHost(fileUrl, internalHost);
            if (StrUtil.isNotBlank(internalUrl)) {
                try {
                    return httpGet(internalUrl);
                } catch (Exception e) {
                    log.warn("COS 内网下载失败，降级公网, url={}, error={}", internalUrl, e.getMessage());
                }
            }
        }
        return publicGet(fileUrl);
    }

    private byte[] ossInternalGet(String fileUrl, OssProperties oss) {
        String host = extractHost(fileUrl);
        if (StrUtil.isNotBlank(host) && host.contains(".aliyuncs.com") && !host.contains("-internal.")) {
            String internalHost = host.replace(".aliyuncs.com", "-internal.aliyuncs.com");
            String internalUrl = replaceHost(fileUrl, internalHost);
            if (StrUtil.isNotBlank(internalUrl)) {
                try {
                    return httpGet(internalUrl);
                } catch (Exception e) {
                    log.warn("OSS 内网下载失败，降级公网, url={}, error={}", internalUrl, e.getMessage());
                }
            }
        }
        return publicGet(fileUrl);
    }

    private byte[] readLocalFile(String fileUrl, OssProperties oss) {
        try {
            String normalized = normalizeLocalFileUrl(fileUrl, oss);
            if (StrUtil.isNotBlank(normalized)
                    && normalized.startsWith(Constants.RESOURCE_PREFIX)
                    && !normalized.contains("..")) {
                Path baseDir = Paths.get(RightHandAppConfig.getProfile())
                        .toAbsolutePath()
                        .normalize();
                String localPath = RightHandAppConfig.getProfile() + normalized.replace(Constants.RESOURCE_PREFIX, "");
                Path filePath = Paths.get(localPath).toAbsolutePath().normalize();
                if (filePath.startsWith(baseDir) && Files.exists(filePath)) {
                    byte[] bytes = Files.readAllBytes(filePath);
                    checkSize(bytes);
                    return bytes;
                }
                log.warn("本地图片不存在或路径非法，降级公网, fileUrl={}", fileUrl);
            }
        } catch (ImageModerationException e) {
            throw e;
        } catch (Exception e) {
            log.warn("本地图片读取失败，降级公网, fileUrl={}, error={}", fileUrl, e.getMessage());
        }
        return publicGet(fileUrl);
    }

    private byte[] publicGet(String fileUrl) {
        try {
            return httpGet(fileUrl);
        } catch (Exception e) {
            log.error("公网下载图片失败, url={}, error={}", fileUrl, e.getMessage(), e);
            throw new ImageModerationException("图片下载失败", e);
        }
    }

    private byte[] httpGet(String url) {
        try (HttpResponse response = HttpRequest.get(url)
                .setConnectionTimeout(CONNECT_TIMEOUT_MS)
                .setReadTimeout(READ_TIMEOUT_MS)
                .execute()) {
            if (!response.isOk()) {
                throw new ImageModerationException("图片下载状态异常:" + response.getStatus());
            }
            byte[] bytes = response.bodyBytes();
            checkSize(bytes);
            return bytes;
        }
    }

    private void checkSize(byte[] bytes) {
        if (Objects.isNull(bytes) || bytes.length == 0) {
            log.error("下载到的图片字节为空");
            throw new ImageModerationException("图片内容为空");
        }
        if (bytes.length > MAX_BYTES) {
            log.error("图片字节超过上限, size={}B", bytes.length);
            throw new ImageModerationException("图片过大");
        }
    }

    private String replaceHost(String fileUrl, String newHost) {
        try {
            URI uri = URI.create(fileUrl);
            String scheme = StrUtil.isBlank(uri.getScheme()) ? "https" : uri.getScheme();
            StringBuilder sb = new StringBuilder();
            sb.append(scheme).append("://").append(newHost);
            if (StrUtil.isNotBlank(uri.getRawPath())) {
                sb.append(uri.getRawPath());
            }
            if (StrUtil.isNotBlank(uri.getRawQuery())) {
                sb.append("?").append(uri.getRawQuery());
            }
            return sb.toString();
        } catch (Exception e) {
            log.warn("内网域名拼装失败, fileUrl={}, error={}", fileUrl, e.getMessage());
            return null;
        }
    }

    private String extractHost(String fileUrl) {
        try {
            return URI.create(fileUrl).getHost();
        } catch (Exception e) {
            return null;
        }
    }

    private String normalizeLocalFileUrl(String fileUrl, OssProperties oss) {
        if (StrUtil.isBlank(fileUrl)) {
            return fileUrl;
        }
        if (fileUrl.startsWith(Constants.RESOURCE_PREFIX)) {
            return fileUrl;
        }
        String localDomain = Objects.isNull(oss) ? null : oss.getLocalDomain();
        if (StrUtil.isBlank(localDomain)) {
            return fileUrl;
        }
        String domain = localDomain.endsWith("/") ? localDomain.substring(0, localDomain.length() - 1) : localDomain;
        if (fileUrl.length() > domain.length()
                && fileUrl.startsWith(domain)
                && fileUrl.charAt(domain.length()) == '/') {
            return fileUrl.substring(domain.length());
        }
        return fileUrl;
    }
}
