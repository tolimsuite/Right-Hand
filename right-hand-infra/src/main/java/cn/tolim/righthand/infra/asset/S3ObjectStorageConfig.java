package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.validation.Validate;

public record S3ObjectStorageConfig(
        String endpoint,
        String region,
        String bucket,
        String accessKey,
        String secretKey,
        boolean pathStyle) {

    public S3ObjectStorageConfig {
        Validate.notBlank(endpoint, "endpoint");
        Validate.notBlank(region, "region");
        Validate.notBlank(bucket, "bucket");
        Validate.notBlank(accessKey, "accessKey");
        Validate.notBlank(secretKey, "secretKey");
    }
}
