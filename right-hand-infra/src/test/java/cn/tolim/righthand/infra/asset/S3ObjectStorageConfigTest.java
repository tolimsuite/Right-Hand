package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class S3ObjectStorageConfigTest {

    @Test
    void exposesConfiguredValues() {
        S3ObjectStorageConfig config = new S3ObjectStorageConfig(
                "https://oss-cn-hangzhou.aliyuncs.com", "cn-hangzhou", "canvas-assets",
                "access-key", "secret-key", false);

        assertEquals("https://oss-cn-hangzhou.aliyuncs.com", config.endpoint());
        assertEquals("cn-hangzhou", config.region());
        assertEquals("canvas-assets", config.bucket());
        assertEquals("access-key", config.accessKey());
        assertEquals("secret-key", config.secretKey());
        assertFalse(config.pathStyle());
    }

    @Test
    void rejectsBlankEndpoint() {
        assertInvalidArgument(null, "cn-hangzhou", "canvas-assets", "access-key", "secret-key");
        assertInvalidArgument(" ", "cn-hangzhou", "canvas-assets", "access-key", "secret-key");
    }

    @Test
    void rejectsBlankRegion() {
        assertInvalidArgument("http://localhost:9000", null, "canvas-assets", "access-key", "secret-key");
        assertInvalidArgument("http://localhost:9000", " ", "canvas-assets", "access-key", "secret-key");
    }

    @Test
    void rejectsBlankBucket() {
        assertInvalidArgument("http://localhost:9000", "us-east-1", null, "access-key", "secret-key");
        assertInvalidArgument("http://localhost:9000", "us-east-1", " ", "access-key", "secret-key");
    }

    @Test
    void rejectsBlankAccessKey() {
        assertInvalidArgument("http://localhost:9000", "us-east-1", "canvas-assets", null, "secret-key");
        assertInvalidArgument("http://localhost:9000", "us-east-1", "canvas-assets", " ", "secret-key");
    }

    @Test
    void rejectsBlankSecretKey() {
        assertInvalidArgument("http://localhost:9000", "us-east-1", "canvas-assets", "access-key", null);
        assertInvalidArgument("http://localhost:9000", "us-east-1", "canvas-assets", "access-key", " ");
    }

    private static void assertInvalidArgument(String endpoint, String region, String bucket,
                                              String accessKey, String secretKey) {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> new S3ObjectStorageConfig(endpoint, region, bucket, accessKey, secretKey, true))
                        .errorCode());
    }
}
