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
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.net.URI;
import java.util.Optional;
import java.util.UUID;

public final class S3ObjectStorage implements ObjectStorage {

    private static final String OBJECT_SCHEME = "s3";
    private static final String OBJECT_SUFFIX = ".bin";

    private final S3ObjectStorageConfig config;
    private final S3Client client;

    public S3ObjectStorage(S3ObjectStorageConfig config) {
        this(config, buildClient(config));
    }

    S3ObjectStorage(S3ObjectStorageConfig config, S3Client client) {
        this.config = config;
        this.client = client;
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
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(config.accessKey(), config.secretKey())))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(config.pathStyle())
                        .build())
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
