package com.righthand.asset.storage;

import com.righthand.asset.configuration.AssetProperties;
import com.righthand.asset.service.asset.AssetContentException;
import com.righthand.asset.service.storage.AssetStorage;
import com.righthand.asset.service.storage.AssetStorageProvider;
import com.righthand.asset.service.storage.StoredAsset;
import com.righthand.asset.service.storage.StoredAssetFile;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class HttpRemoteAssetStorage implements AssetStorage {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);
    private static final int READ_BUFFER_SIZE = 8192;
    private static final int MAX_CONTENT_TYPE_LENGTH = 128;
    private static final String WRITE_FAILED = "ASSET_STORAGE_WRITE_FAILED";
    private static final String READ_FAILED = "ASSET_STORAGE_READ_FAILED";
    private static final String DELETE_FAILED = "ASSET_STORAGE_DELETE_FAILED";
    private static final String LIST_FAILED = "ASSET_STORAGE_LIST_FAILED";
    private static final String REDIRECT_NOT_ALLOWED = "ASSET_STORAGE_REDIRECT_NOT_ALLOWED";
    private final HttpClient httpClient;
    private final AssetHostAllowlist allowedHosts;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final long maxContentBytes;
    private final URI baseUri;
    private final String token;

    public HttpRemoteAssetStorage(AssetProperties properties) {
        if (properties.getMaxDownloadBytes() <= 0) {
            throw new IllegalStateException("right-hand.asset.max-download-bytes must be positive.");
        }
        this.maxContentBytes = properties.getMaxDownloadBytes();
        AssetProperties.Remote remote = properties.getRemote();
        this.allowedHosts = new AssetHostAllowlist(remote.getAllowedHosts(), "right-hand.asset.remote.allowed-hosts");
        this.baseUri = parseBaseUri(remote.getBaseUrl());
        this.token = validateToken(remote.getToken());
        if (baseUri != null && !allowedHosts.allows(baseUri.getHost())) {
            throw new IllegalStateException(
                    "right-hand.asset.remote.base-url host is not allowed: " + baseUri.getHost() + ".");
        }
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public AssetStorageProvider provider() {
        return AssetStorageProvider.HTTP_REMOTE;
    }

    @Override
    public boolean isConfigured() {
        return baseUri != null;
    }

    @Override
    public StoredAsset store(byte[] content, String contentType) {
        String normalizedContentType = requireValidContentType(contentType);
        String storageKey = AssetStorageKey.generate();
        URI uri = objectUri(storageKey);
        HttpRequest request = authorized(requestBuilder(uri))
                .header("Content-Type", normalizedContentType)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                .build();
        HttpResponse<Void> response = send(request, HttpResponse.BodyHandlers.discarding(), WRITE_FAILED,
                "Asset content could not be stored");
        int status = response.statusCode();
        rejectRedirect(status);
        if (status < 200 || status >= 300) {
            throw new AssetContentException(
                    WRITE_FAILED, "Asset content could not be stored (HTTP status " + status + ").");
        }
        return new StoredAsset(storageKey, normalizedContentType, content.length,
                AssetContentDigest.sha256(content));
    }

    @Override
    public Optional<byte[]> load(String storageKey) {
        URI uri = objectUri(storageKey);
        HttpRequest request = authorized(requestBuilder(uri)).GET().build();
        HttpResponse<InputStream> response = send(request, HttpResponse.BodyHandlers.ofInputStream(), READ_FAILED,
                "Asset content could not be read");
        try (InputStream body = response.body()) {
            int status = response.statusCode();
            if (status == 404) {
                return Optional.empty();
            }
            rejectRedirect(status);
            if (status < 200 || status >= 300) {
                throw new AssetContentException(
                        READ_FAILED, "Asset content could not be read (HTTP status " + status + ").");
            }
            requireMediaType(response.headers(), false);
            return Optional.of(readLimited(body, READ_FAILED,
                    "Asset content exceeds the maximum stored content size of " + maxContentBytes + " bytes."));
        } catch (IOException exception) {
            throw new AssetContentException(READ_FAILED, "Asset content could not be read.", exception);
        }
    }

    @Override
    public void delete(String storageKey) {
        URI uri = objectUri(storageKey);
        HttpRequest request = authorized(requestBuilder(uri)).DELETE().build();
        HttpResponse<Void> response = send(request, HttpResponse.BodyHandlers.discarding(), DELETE_FAILED,
                "Asset content could not be deleted");
        int status = response.statusCode();
        rejectRedirect(status);
        if (status == 404 || (status >= 200 && status < 300)) {
            return;
        }
        throw new AssetContentException(
                DELETE_FAILED, "Asset content could not be deleted (HTTP status " + status + ").");
    }

    @Override
    public List<StoredAssetFile> listStoredFiles() {
        URI uri = requireConfigured();
        HttpRequest request = authorized(requestBuilder(uri))
                .header("Accept", MediaType.APPLICATION_JSON_VALUE)
                .GET()
                .build();
        HttpResponse<InputStream> response = send(request, HttpResponse.BodyHandlers.ofInputStream(), LIST_FAILED,
                "Asset content could not be listed");
        try (InputStream body = response.body()) {
            int status = response.statusCode();
            rejectRedirect(status);
            if (status < 200 || status >= 300) {
                throw new AssetContentException(
                        LIST_FAILED, "Asset content could not be listed (HTTP status " + status + ").");
            }
            requireMediaType(response.headers(), true);
            byte[] payload = readLimited(body, LIST_FAILED,
                    "Asset content listing exceeds the maximum response size of " + maxContentBytes + " bytes.");
            return parseStoredFiles(payload);
        } catch (IOException exception) {
            throw new AssetContentException(LIST_FAILED, "Asset content could not be listed.", exception);
        }
    }

    private List<StoredAssetFile> parseStoredFiles(byte[] payload) {
        JsonNode root;
        try {
            root = objectMapper.readTree(new String(payload, StandardCharsets.UTF_8));
        } catch (JacksonException exception) {
            throw new AssetContentException(LIST_FAILED, "Asset storage listing is not valid JSON.", exception);
        }
        if (root == null || !root.isArray()) {
            throw new AssetContentException(LIST_FAILED, "Asset storage listing must be a JSON array.");
        }
        List<StoredAssetFile> files = new ArrayList<>();
        for (JsonNode item : root) {
            if (item == null || !item.isObject()) {
                throw new AssetContentException(LIST_FAILED, "Asset storage listing entry must be an object.");
            }
            JsonNode keyNode = item.get("key");
            JsonNode lastModifiedNode = item.get("lastModified");
            if (keyNode == null || !keyNode.isString()) {
                throw new AssetContentException(LIST_FAILED, "Asset storage listing entry has an invalid key.");
            }
            String storageKey = keyNode.stringValue();
            try {
                AssetStorageKey.requireValid(storageKey);
            } catch (AssetContentException exception) {
                throw new AssetContentException(
                        LIST_FAILED, "Asset storage listing entry has an invalid key.", exception);
            }
            if (lastModifiedNode == null || !lastModifiedNode.isString()) {
                throw new AssetContentException(
                        LIST_FAILED, "Asset storage listing entry has an invalid lastModified value.");
            }
            Instant lastModified;
            try {
                lastModified = Instant.parse(lastModifiedNode.stringValue());
            } catch (DateTimeParseException exception) {
                throw new AssetContentException(
                        LIST_FAILED, "Asset storage listing entry has an invalid lastModified value.", exception);
            }
            files.add(new StoredAssetFile(storageKey, lastModified));
        }
        files.sort(Comparator.comparing(StoredAssetFile::storageKey));
        return List.copyOf(files);
    }

    private URI objectUri(String storageKey) {
        AssetStorageKey.requireValid(storageKey);
        return requireConfigured().resolve(storageKey);
    }

    private URI requireConfigured() {
        if (baseUri == null) {
            throw new IllegalStateException(
                    "right-hand.asset.remote.base-url must be configured for HTTP_REMOTE asset storage.");
        }
        return baseUri;
    }

    private HttpRequest.Builder requestBuilder(URI uri) {
        return HttpRequest.newBuilder(uri).timeout(REQUEST_TIMEOUT);
    }

    private HttpRequest.Builder authorized(HttpRequest.Builder builder) {
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return builder;
    }

    private <T> HttpResponse<T> send(
            HttpRequest request, HttpResponse.BodyHandler<T> bodyHandler, String errorCode, String failureMessage) {
        try {
            return httpClient.send(request, bodyHandler);
        } catch (IOException exception) {
            throw new AssetContentException(errorCode, failureMessage + ".", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssetContentException(
                    errorCode, failureMessage + " because the request was interrupted.", exception);
        }
    }

    private static void rejectRedirect(int status) {
        if (status >= 300 && status < 400) {
            throw new AssetContentException(
                    REDIRECT_NOT_ALLOWED, "Asset storage redirect is not allowed (HTTP status " + status + ").");
        }
    }

    private static void requireMediaType(HttpHeaders headers, boolean requireJson) {
        String header = headers.firstValue("Content-Type").filter(StringUtils::hasText).orElse(null);
        if (header == null) {
            throw new AssetContentException(
                    requireJson ? LIST_FAILED : READ_FAILED, "Asset storage response is missing Content-Type.");
        }
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(header);
        } catch (InvalidMediaTypeException exception) {
            throw new AssetContentException(
                    requireJson ? LIST_FAILED : READ_FAILED,
                    "Asset storage response has an invalid Content-Type.",
                    exception);
        }
        if (mediaType.isWildcardType() || mediaType.isWildcardSubtype()) {
            throw new AssetContentException(
                    requireJson ? LIST_FAILED : READ_FAILED,
                    "Asset storage response has a wildcard Content-Type.");
        }
        if (mediaType.toString().length() > MAX_CONTENT_TYPE_LENGTH) {
            throw new AssetContentException(
                    requireJson ? LIST_FAILED : READ_FAILED,
                    "Asset storage response Content-Type exceeds " + MAX_CONTENT_TYPE_LENGTH + " characters.");
        }
        if (requireJson && !mediaType.isCompatibleWith(MediaType.APPLICATION_JSON)) {
            throw new AssetContentException(LIST_FAILED, "Asset storage listing must use application/json.");
        }
    }

    private static String requireValidContentType(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            throw new AssetContentException("ASSET_STORAGE_CONTENT_TYPE_INVALID", "Asset content type is invalid.");
        }
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(contentType);
        } catch (InvalidMediaTypeException exception) {
            throw new AssetContentException(
                    "ASSET_STORAGE_CONTENT_TYPE_INVALID", "Asset content type is invalid.", exception);
        }
        String value = mediaType.toString();
        if (mediaType.isWildcardType() || mediaType.isWildcardSubtype()
                || value.length() > MAX_CONTENT_TYPE_LENGTH) {
            throw new AssetContentException("ASSET_STORAGE_CONTENT_TYPE_INVALID", "Asset content type is invalid.");
        }
        return value;
    }

    private byte[] readLimited(InputStream body, String errorCode, String tooLargeMessage) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[READ_BUFFER_SIZE];
        long total = 0;
        int read;
        while ((read = body.read(buffer)) != -1) {
            if (read > maxContentBytes - total) {
                throw new AssetContentException(errorCode, tooLargeMessage);
            }
            total += read;
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static URI parseBaseUri(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return null;
        }
        String trimmed = baseUrl.trim();
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("right-hand.asset.remote.base-url is invalid.", exception);
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null) {
            throw new IllegalStateException("right-hand.asset.remote.base-url must use http or https.");
        }
        String normalizedScheme = scheme.toLowerCase(Locale.ROOT);
        if (!normalizedScheme.equals("http") && !normalizedScheme.equals("https")) {
            throw new IllegalStateException("right-hand.asset.remote.base-url must use http or https.");
        }
        if (uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalStateException(
                    "right-hand.asset.remote.base-url must not contain user info, query or fragment.");
        }
        String normalized = trimmed.endsWith("/") ? trimmed : trimmed + "/";
        return URI.create(normalized);
    }

    private static String validateToken(String token) {
        if (!StringUtils.hasText(token)) {
            return null;
        }
        if (token.chars().anyMatch(Character::isISOControl) || token.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalStateException(
                    "right-hand.asset.remote.token must not contain whitespace or control characters.");
        }
        return token;
    }
}
