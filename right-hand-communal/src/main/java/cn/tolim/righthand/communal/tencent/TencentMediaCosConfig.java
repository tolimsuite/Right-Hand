package cn.tolim.righthand.communal.tencent;

public record TencentMediaCosConfig(
        String region,
        String bucketName,
        String secretId,
        String secretKey,
        String stagingPrefix,
        String outputPrefix,
        boolean legacy) {
    public boolean configured() {
        return region != null
                && !region.isBlank()
                && bucketName != null
                && !bucketName.isBlank()
                && secretId != null
                && !secretId.isBlank()
                && secretKey != null
                && !secretKey.isBlank();
    }
}
