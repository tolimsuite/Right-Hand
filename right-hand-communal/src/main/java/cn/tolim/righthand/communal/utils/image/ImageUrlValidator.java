package cn.tolim.righthand.communal.utils.image;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.MalformedURLException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ImageUrlValidator {
    private static final Logger log = LoggerFactory.getLogger(ImageUrlValidator.class);

    private static final String SCHEME_HTTP = "http";
    private static final String SCHEME_HTTPS = "https";

    private static final String IMAGE_PREFIX = "image/";

    private static final int DEFAULT_CONNECT_TIMEOUT_MS = 3000;
    private static final int DEFAULT_READ_TIMEOUT_MS = 4000;

    private static final String DEFAULT_USER_AGENT = "Mozilla/5.0 (compatible; RightHand-ImageUrlValidator/1.0)";

    private static final int HTTP_BAD_REQUEST = 400;
    private static final int HTTP_METHOD_NOT_ALLOWED = 405;
    private static final int HTTP_NOT_IMPLEMENTED = 501;

    private ImageUrlValidator() {}

    public static boolean isValidImageUrl(String url) {
        return validateImageUrlFormat(url).isValid();
    }

    public static boolean isValidRemoteImageUrl(String url) {
        return validateRemoteImageUrl(url).isValid();
    }

    public static ImageUrlValidationResult validateImageUrlFormat(String url) {
        if (StrUtil.isBlank(url)) {
            return ImageUrlValidationResult.fail(ImageUrlValidationCode.EMPTY_URL);
        }
        URI uri;
        try {
            uri = new URI(url.trim());
        } catch (URISyntaxException e) {
            return ImageUrlValidationResult.fail(ImageUrlValidationCode.INVALID_URL);
        }
        String scheme = uri.getScheme();
        if (StrUtil.isBlank(scheme)) {
            return ImageUrlValidationResult.fail(ImageUrlValidationCode.UNSUPPORTED_PROTOCOL);
        }
        String lowerScheme = scheme.toLowerCase(Locale.ROOT);
        if (!Objects.equals(SCHEME_HTTP, lowerScheme) && !Objects.equals(SCHEME_HTTPS, lowerScheme)) {
            return ImageUrlValidationResult.fail(ImageUrlValidationCode.UNSUPPORTED_PROTOCOL);
        }
        if (StrUtil.isBlank(uri.getHost())) {
            return ImageUrlValidationResult.fail(ImageUrlValidationCode.MISSING_HOST);
        }
        if (isPrivateOrMetadataHost(uri.getHost())) {
            return ImageUrlValidationResult.fail(ImageUrlValidationCode.PRIVATE_ADDRESS);
        }
        return ImageUrlValidationResult.ok(null, null, false);
    }

    private static boolean isPrivateOrMetadataHost(String host) {
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress addr : addresses) {
                if (addr.isAnyLocalAddress()
                        || addr.isLoopbackAddress()
                        || addr.isSiteLocalAddress()
                        || addr.isLinkLocalAddress()
                        || addr.isMulticastAddress()) {
                    return true;
                }
                String ip = addr.getHostAddress();
                if (ip != null && (ip.startsWith("169.254.") || ip.startsWith("127.") || ip.equals("::1"))) {
                    return true;
                }
            }
            return false;
        } catch (UnknownHostException e) {
            log.info(Messages.get("log.communal.utils.image.image_url_validator.1", host));
            return true;
        }
    }

    public static ImageUrlValidationResult validateRemoteImageUrl(String url) {
        return validateRemoteImageUrl(url, DEFAULT_CONNECT_TIMEOUT_MS, DEFAULT_READ_TIMEOUT_MS);
    }

    public static ImageUrlValidationResult validateRemoteImageUrl(String url, int connectTimeoutMs, int readTimeoutMs) {
        ImageUrlValidationResult formatResult = validateImageUrlFormat(url);
        if (!formatResult.isValid()) {
            return formatResult;
        }
        int connectTimeout = connectTimeoutMs > 0 ? connectTimeoutMs : DEFAULT_CONNECT_TIMEOUT_MS;
        int readTimeout = readTimeoutMs > 0 ? readTimeoutMs : DEFAULT_READ_TIMEOUT_MS;

        HeadProbe headProbe = probe(url, "HEAD", connectTimeout, readTimeout);
        if (headProbe.ioError != null) {
            return classifyIoError(headProbe.ioError);
        }
        int headStatus = headProbe.status;

        if (isSuccessStatus(headStatus)) {
            ImageUrlValidationResult headResult = evaluateContentType(headStatus, headProbe.contentType, false);
            if (headResult.isValid()) {
                return headResult;
            }
            if (headResult.getCode() != ImageUrlValidationCode.EMPTY_CONTENT_TYPE
                    && headResult.getCode() != ImageUrlValidationCode.NOT_IMAGE) {
                return headResult;
            }
        } else if (!isHeadUnsupported(headStatus)) {
            return ImageUrlValidationResult.fail(
                    ImageUrlValidationCode.BAD_STATUS, headStatus, headProbe.contentType, false);
        }

        HeadProbe getProbe = probe(url, "GET", connectTimeout, readTimeout);
        if (getProbe.ioError != null) {
            ImageUrlValidationResult ioResult = classifyIoError(getProbe.ioError);
            if (ioResult.getCode() == ImageUrlValidationCode.UNKNOWN
                    || ioResult.getCode() == ImageUrlValidationCode.CONNECT_FAILED) {
                return ImageUrlValidationResult.fail(ImageUrlValidationCode.HEAD_AND_GET_FAILED, null, null, true);
            }
            return ioResult;
        }
        int getStatus = getProbe.status;
        if (isSuccessStatus(getStatus)) {
            return evaluateContentType(getStatus, getProbe.contentType, true);
        }
        return ImageUrlValidationResult.fail(ImageUrlValidationCode.BAD_STATUS, getStatus, getProbe.contentType, true);
    }

    private static HeadProbe probe(String url, String method, int connectTimeout, int readTimeout) {
        HttpURLConnection conn = null;
        HeadProbe probe = new HeadProbe();
        try {
            URL realUrl = new URL(url.trim());
            if (isPrivateOrMetadataHost(realUrl.getHost())) {
                probe.ioError = new IOException(Messages.get("error.communal.utils.image.image_url_validator.1"));
                return probe;
            }
            conn = (HttpURLConnection) realUrl.openConnection();
            conn.setRequestMethod(method);
            conn.setConnectTimeout(connectTimeout);
            conn.setReadTimeout(readTimeout);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", DEFAULT_USER_AGENT);
            conn.setRequestProperty("Accept", "image/*,*/*;q=0.8");
            conn.setRequestProperty("Connection", "close");
            conn.setDoInput(true);
            conn.setDoOutput(false);
            conn.connect();
            probe.status = conn.getResponseCode();
            probe.contentType = conn.getContentType();
        } catch (MalformedURLException e) {
            probe.ioError = e;
        } catch (IOException e) {
            probe.ioError = e;
        } catch (RuntimeException e) {
            probe.ioError = e;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Exception ignore) {
                }
            }
        }
        return probe;
    }

    private static boolean isSuccessStatus(int status) {
        return status >= 200 && status < 300;
    }

    private static boolean isHeadUnsupported(int status) {
        return status == HTTP_METHOD_NOT_ALLOWED || status == HTTP_BAD_REQUEST || status == HTTP_NOT_IMPLEMENTED;
    }

    private static ImageUrlValidationResult evaluateContentType(
            int status, String rawContentType, boolean fallbackGet) {
        if (StrUtil.isBlank(rawContentType)) {
            return ImageUrlValidationResult.fail(ImageUrlValidationCode.EMPTY_CONTENT_TYPE, status, null, fallbackGet);
        }
        String lower = rawContentType.toLowerCase(Locale.ROOT).trim();
        if (!lower.startsWith(IMAGE_PREFIX)) {
            return ImageUrlValidationResult.fail(ImageUrlValidationCode.NOT_IMAGE, status, rawContentType, fallbackGet);
        }
        return ImageUrlValidationResult.ok(status, rawContentType, fallbackGet);
    }

    private static ImageUrlValidationResult classifyIoError(Throwable e) {
        if (e instanceof SocketTimeoutException) {
            log.info(Messages.get("log.communal.utils.image.image_url_validator.2", e.getMessage()));
            return ImageUrlValidationResult.fail(ImageUrlValidationCode.TIMEOUT);
        }
        if (e instanceof MalformedURLException) {
            log.info(Messages.get("log.communal.utils.image.image_url_validator.3", e.getMessage()));
            return ImageUrlValidationResult.fail(ImageUrlValidationCode.INVALID_URL);
        }
        if (e instanceof IOException) {
            log.info(Messages.get("log.communal.utils.image.image_url_validator.4", e.getMessage()));
            return ImageUrlValidationResult.fail(ImageUrlValidationCode.CONNECT_FAILED);
        }
        log.info(Messages.get(
                "log.communal.utils.image.image_url_validator.5", e.getClass().getSimpleName(), e.getMessage()));
        return ImageUrlValidationResult.fail(ImageUrlValidationCode.UNKNOWN);
    }

    private static final class HeadProbe {
        int status;
        String contentType;
        Throwable ioError;
    }

    private static final java.util.concurrent.ExecutorService BATCH_EXECUTOR =
            new java.util.concurrent.ThreadPoolExecutor(
                    4,
                    16,
                    60L,
                    java.util.concurrent.TimeUnit.SECONDS,
                    new java.util.concurrent.LinkedBlockingQueue<>(256),
                    r -> {
                        Thread t = new Thread(r, "image-url-validator-" + System.nanoTime());
                        t.setDaemon(true);
                        return t;
                    },
                    new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());

    public static java.util.List<ImageUrlValidationResult> validateRemoteImageUrlsParallel(
            java.util.List<String> urls) {
        if (urls == null || urls.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        java.util.List<java.util.concurrent.CompletableFuture<ImageUrlValidationResult>> futures =
                new java.util.ArrayList<>(urls.size());
        for (String url : urls) {
            futures.add(java.util.concurrent.CompletableFuture.supplyAsync(
                    () -> validateRemoteImageUrl(url), BATCH_EXECUTOR));
        }
        java.util.List<ImageUrlValidationResult> results = new java.util.ArrayList<>(urls.size());
        for (java.util.concurrent.CompletableFuture<ImageUrlValidationResult> f : futures) {
            try {
                results.add(f.get());
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                results.add(ImageUrlValidationResult.fail(ImageUrlValidationCode.UNKNOWN));
            } catch (java.util.concurrent.ExecutionException ee) {
                log.info(Messages.get("log.communal.utils.image.image_url_validator.6", ee.getMessage()));
                results.add(ImageUrlValidationResult.fail(ImageUrlValidationCode.UNKNOWN));
            }
        }
        return results;
    }
}
