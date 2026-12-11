package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

public final class S3ObjectStorage implements ObjectStorage {

    private static final String OBJECT_SCHEME = "s3";
    private static final String OBJECT_SUFFIX = ".bin";

    private final S3ObjectStorageConfig config;
    private final S3Client client;
    private final S3Presigner presigner;

    public S3ObjectStorage(S3ObjectStorageConfig config) {
        this(config, buildClient(config), buildPresigner(config));
    }

    S3ObjectStorage(S3ObjectStorageConfig config, S3Client client) {
        this(config, client, buildPresigner(config));
    }

    S3ObjectStorage(S3ObjectStorageConfig config, S3Client client, S3Presigner presigner) {
        this.config = Validate.notNull(config, "config");
        this.client = Validate.notNull(client, "client");
        this.presigner = Validate.notNull(presigner, "presigner");
    }

    @Override
    public String put(byte[] content, String mediaType) {
        Validate.notNull(content, "content");
        Validate.notBlank(mediaType, "mediaType");
        String key = UUID.randomUUID() + OBJECT_SUFFIX;
        try {
            client.putObject(PutObjectRequest.builder()
                            .bucket(config.bucket())
                            .key(key)
                            .contentType(mediaType)
                            .build(),
                    RequestBody.fromBytes(content));
        } catch (SdkException exception) {
            throw new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, exception);
        }
        return OBJECT_SCHEME + "://" + config.bucket() + "/" + key;
    }

    @Override
    public Optional<byte[]> get(String uri) {
        String key = resolveKey(uri);
        try {
            return Optional.of(client.getObjectAsBytes(GetObjectRequest.builder()
                            .bucket(config.bucket())
                            .key(key)
                            .build())
                    .asByteArray());
        } catch (NoSuchKeyException missing) {
            return Optional.empty();
        } catch (SdkException exception) {
            throw new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, exception);
        }
    }

    @Override
    public Optional<byte[]> getRange(String uri, long offset, int length) {
        Validate.range(offset, "offset", 0, Long.MAX_VALUE);
        Validate.range(length, "length", 1, Integer.MAX_VALUE);
        long lastByte = offset + length - 1;
        Validate.isTrue(lastByte >= offset, CommunalErrorCode.INVALID_ARGUMENT, "length");
        String key = resolveKey(uri);
        try {
            return Optional.of(client.getObjectAsBytes(GetObjectRequest.builder()
                            .bucket(config.bucket())
                            .key(key)
                            .range("bytes=" + offset + "-" + lastByte)
                            .build())
                    .asByteArray());
        } catch (NoSuchKeyException missing) {
            return Optional.empty();
        } catch (SdkException exception) {
            throw new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, exception);
        }
    }

    @Override
    public boolean delete(String uri) {
        String key = resolveKey(uri);
        try {
            client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(config.bucket())
                    .key(key)
                    .build());
        } catch (SdkException exception) {
            throw new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, exception);
        }
        return true;
    }

    @Override
    public Optional<String> presign(String uri, Duration ttl) {
        ValidateTtl.requirePositive(ttl);
        String key = resolveKey(uri);
        try {
            return Optional.of(presigner.presignGetObject(GetObjectPresignRequest.builder()
                            .signatureDuration(ttl)
                            .getObjectRequest(GetObjectRequest.builder()
                                    .bucket(config.bucket())
                                    .key(key)
                                    .build())
                            .build())
                    .url()
                    .toString());
        } catch (SdkException exception) {
            throw new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, exception);
        }
    }

    private String resolveKey(String uri) {
        Validate.notBlank(uri, "uri");
        URI parsed;
        try {
            parsed = URI.create(uri);
        } catch (IllegalArgumentException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, "uri");
        }
        if (!OBJECT_SCHEME.equals(parsed.getScheme()) || !config.bucket().equals(parsed.getAuthority())) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "uri");
        }
        String path = parsed.getPath();
        if (path == null || !path.startsWith("/")) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "uri");
        }
        String key = path.substring(1);
        if (key.isBlank()) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "uri");
        }
        return key;
    }

    private static S3Client buildClient(S3ObjectStorageConfig config) {
        Validate.notNull(config, "config");
        return S3Client.builder()
                .endpointOverride(endpointUri(config.endpoint()))
                .region(Region.of(config.region()))
                .credentialsProvider(credentials(config))
                .serviceConfiguration(serviceConfiguration(config))
                .build();
    }

    private static S3Presigner buildPresigner(S3ObjectStorageConfig config) {
        Validate.notNull(config, "config");
        return S3Presigner.builder()
                .endpointOverride(endpointUri(config.endpoint()))
                .region(Region.of(config.region()))
                .credentialsProvider(credentials(config))
                .serviceConfiguration(serviceConfiguration(config))
                .build();
    }

    private static StaticCredentialsProvider credentials(S3ObjectStorageConfig config) {
        return StaticCredentialsProvider.create(
                AwsBasicCredentials.create(config.accessKey(), config.secretKey()));
    }

    private static S3Configuration serviceConfiguration(S3ObjectStorageConfig config) {
        return S3Configuration.builder()
                .pathStyleAccessEnabled(config.pathStyle())
                .build();
    }

    private static URI endpointUri(String endpoint) {
        try {
            return URI.create(endpoint);
        } catch (IllegalArgumentException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, "endpoint");
        }
    }
}
