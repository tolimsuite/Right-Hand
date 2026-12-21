package cn.tolim.righthand.application.core.media.util;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class MediaBytesFetcher {

    public static final int DEFAULT_MAX_BYTES = 8 * 1024 * 1024;

    private static final int READ_BUFFER_BYTES = 8 * 1024;

    private static final int TIMEOUT_MS = 5000;

    private static final Content EMPTY = new Content(new byte[0], false);

    private MediaBytesFetcher() {}

    public record Content(byte[] bytes, boolean truncated, Integer httpStatus, String failureKind) {
        public Content(byte[] bytes, boolean truncated) {
            this(bytes, truncated, null, null);
        }

        public boolean isEmpty() {
            return bytes.length == 0;
        }
    }

    private static Content failed(Integer status, String kind) {
        return new Content(new byte[0], false, status, kind);
    }

    public static Content fetch(String fullUrl) {
        return fetch(fullUrl, DEFAULT_MAX_BYTES);
    }

    public static Content fetch(String fullUrl, int maxBytes) {
        return fetch(fullUrl, maxBytes, TIMEOUT_MS);
    }

    public static Content fetch(String fullUrl, int maxBytes, int timeoutMs) {
        if (StrUtil.isBlank(fullUrl) || maxBytes <= 0 || timeoutMs <= 0) {
            return EMPTY;
        }
        if (fullUrl.startsWith(Constants.RESOURCE_PREFIX + "/")) {
            return fetchLocalUpload(fullUrl, maxBytes);
        }
        try {
            return PublicMediaHttp.get(fullUrl, timeoutMs, response -> {
                if (response.getCode() != HttpURLConnection.HTTP_OK || response.getEntity() == null) {
                    return failed(response.getCode(), "HTTP_STATUS_OR_EMPTY_BODY");
                }
                return readLimited(response.getEntity().getContent(), maxBytes);
            });
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.util.media_bytes_fetcher.1",
                    ex.getClass().getSimpleName()));
            return failed(null, ex.getClass().getSimpleName());
        }
    }

    public static Content fetchAuthorized(String locator, int maxBytes, int timeoutMs) {
        try {
            var result = SpringUtils.getBean(
                            cn.tolim.righthand.communal.integration.oss.core.ManagedStorageResourceReader.class)
                    .read(locator, maxBytes, timeoutMs);
            return new Content(result.bytes(), result.truncated(), result.httpStatus(), result.failureKind());
        } catch (Exception failure) {
            return failed(null, failure.getClass().getSimpleName());
        }
    }

    private static Content fetchLocalUpload(String source, int maxBytes) {
        try {
            URI uri = URI.create(source);
            String path = uri.getPath();
            String prefix = Constants.RESOURCE_PREFIX + "/upload/";
            if (uri.getRawQuery() != null
                    || uri.getRawFragment() != null
                    || path == null
                    || !path.startsWith(prefix)
                    || path.contains("..")
                    || path.contains("\\")
                    || StrUtil.isBlank(RightHandAppConfig.getProfile())) {
                log.warn(Messages.get("log.application_core.media.util.media_bytes_fetcher.2"));
                return EMPTY;
            }
            Path base = Path.of(RightHandAppConfig.getProfile()).toRealPath();
            Path file = base.resolve(path.substring(Constants.RESOURCE_PREFIX.length() + 1))
                    .normalize()
                    .toRealPath();
            if (!file.startsWith(base.resolve("upload")) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                log.warn(Messages.get("log.application_core.media.util.media_bytes_fetcher.3"));
                return EMPTY;
            }
            try (InputStream stream = Files.newInputStream(file)) {
                return readLimited(stream, maxBytes);
            }
        } catch (IOException | IllegalArgumentException ex) {
            log.warn(Messages.get(
                    "log.application_core.media.util.media_bytes_fetcher.4",
                    ex.getClass().getSimpleName()));
            return EMPTY;
        }
    }

    private static Content readLimited(InputStream stream, int maxBytes) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[READ_BUFFER_BYTES];
        boolean truncated = false;
        int read;
        while ((read = stream.read(chunk)) > 0) {
            int remaining = maxBytes - buffer.size();
            if (read > remaining) {
                buffer.write(chunk, 0, remaining);
                truncated = true;
                break;
            }
            buffer.write(chunk, 0, read);
        }
        return new Content(buffer.toByteArray(), truncated);
    }
}
