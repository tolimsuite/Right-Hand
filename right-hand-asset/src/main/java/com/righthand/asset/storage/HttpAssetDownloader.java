package com.righthand.asset.storage;

import com.righthand.asset.configuration.AssetProperties;
import com.righthand.asset.service.asset.AssetContentException;
import com.righthand.asset.service.storage.AssetDownloader;
import com.righthand.asset.service.storage.DownloadedContent;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.OptionalLong;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class HttpAssetDownloader implements AssetDownloader {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);
    private static final int MAX_CONTENT_TYPE_LENGTH = 128;
    private static final int READ_BUFFER_SIZE = 8192;
    private final HttpClient httpClient;
    private final AssetHostAllowlist allowedHosts;
    private final long maxDownloadBytes;

    public HttpAssetDownloader(AssetProperties properties) {
        if (properties.getMaxDownloadBytes() <= 0) {
            throw new IllegalStateException("right-hand.asset.max-download-bytes must be positive.");
        }
        this.maxDownloadBytes = properties.getMaxDownloadBytes();
        this.allowedHosts = new AssetHostAllowlist(properties.getAllowedHosts());
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public DownloadedContent download(String url) {
        URI uri = parseAllowedUri(url);
        if (!allowedHosts.allows(uri.getHost())) {
            throw new AssetContentException(
                    "ASSET_DOWNLOAD_HOST_NOT_ALLOWED", "Asset URL host is not allowed: " + uri.getHost() + ".");
        }
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(REQUEST_TIMEOUT).GET().build();
        HttpResponse<InputStream> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException exception) {
            throw new AssetContentException("ASSET_DOWNLOAD_FAILED", "Asset content could not be downloaded.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssetContentException("ASSET_DOWNLOAD_FAILED", "Asset content download was interrupted.", exception);
        }
        try (InputStream body = response.body()) {
            int statusCode = response.statusCode();
            if (statusCode >= 300 && statusCode < 400) {
                throw new AssetContentException(
                        "ASSET_DOWNLOAD_REDIRECT_NOT_ALLOWED",
                        "Asset download redirect is not allowed (HTTP status " + statusCode + ").");
            }
            if (statusCode < 200 || statusCode >= 300) {
                throw new AssetContentException(
                        "ASSET_DOWNLOAD_FAILED", "Asset download failed with HTTP status " + statusCode + ".");
            }
            rejectOversizedDeclaration(response.headers());
            byte[] bytes = readLimited(body);
            return new DownloadedContent(bytes, contentType(response.headers()));
        } catch (IOException exception) {
            throw new AssetContentException("ASSET_DOWNLOAD_FAILED", "Asset content could not be downloaded.", exception);
        }
    }

    private void rejectOversizedDeclaration(HttpHeaders headers) {
        OptionalLong declaredLength;
        try {
            declaredLength = headers.firstValueAsLong("Content-Length");
        } catch (NumberFormatException exception) {
            throw new AssetContentException(
                    "ASSET_DOWNLOAD_FAILED", "Asset response has an invalid content length.", exception);
        }
        if (declaredLength.isPresent() && declaredLength.getAsLong() > maxDownloadBytes) {
            throw tooLarge();
        }
    }

    private byte[] readLimited(InputStream body) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[READ_BUFFER_SIZE];
        long total = 0;
        int read;
        while ((read = body.read(buffer)) != -1) {
            if (read > maxDownloadBytes - total) {
                throw tooLarge();
            }
            total += read;
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private AssetContentException tooLarge() {
        return new AssetContentException(
                "ASSET_DOWNLOAD_TOO_LARGE",
                "Asset content exceeds the maximum download size of " + maxDownloadBytes + " bytes.");
    }

    private static URI parseAllowedUri(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException exception) {
            throw new AssetContentException("INVALID_ASSET_URL", "Asset URL is invalid.", exception);
        }
        String scheme = uri.getScheme();
        if (scheme == null || uri.getHost() == null) {
            throw new AssetContentException("INVALID_ASSET_URL", "Asset URL must use the http or https scheme.");
        }
        String normalizedScheme = scheme.toLowerCase(Locale.ROOT);
        if (!normalizedScheme.equals("http") && !normalizedScheme.equals("https")) {
            throw new AssetContentException("INVALID_ASSET_URL", "Asset URL must use the http or https scheme.");
        }
        return uri;
    }

    private static String contentType(HttpHeaders headers) {
        String header = headers.firstValue("Content-Type")
                .filter(StringUtils::hasText)
                .orElse(MediaType.APPLICATION_OCTET_STREAM_VALUE);
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(header);
        } catch (InvalidMediaTypeException exception) {
            throw new AssetContentException(
                    "ASSET_DOWNLOAD_FAILED", "Asset response has an invalid content type.", exception);
        }
        if (mediaType.isWildcardType() || mediaType.isWildcardSubtype()) {
            return MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
        String value = mediaType.toString();
        if (value.length() > MAX_CONTENT_TYPE_LENGTH) {
            throw new AssetContentException(
                    "ASSET_DOWNLOAD_FAILED",
                    "Asset response content type exceeds " + MAX_CONTENT_TYPE_LENGTH + " characters.");
        }
        return value;
    }
}
