package cn.tolim.righthand.mgt.config.test.tester;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.config.test.ConfigConnectivityTester;
import cn.tolim.righthand.communal.config.test.ConfigTestRequest;
import cn.tolim.righthand.communal.config.test.ConfigTestResult;
import cn.tolim.righthand.support.i18n.Messages;
import com.aliyun.oss.ClientBuilderConfiguration;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.OSSException;
import com.qcloud.cos.COSClient;
import com.qcloud.cos.ClientConfig;
import com.qcloud.cos.auth.BasicCOSCredentials;
import com.qcloud.cos.auth.COSCredentials;
import com.qcloud.cos.exception.CosServiceException;
import com.qcloud.cos.http.HttpProtocol;
import com.qcloud.cos.region.Region;
import com.qiniu.http.Response;
import com.qiniu.storage.BucketManager;
import com.qiniu.storage.Configuration;
import com.qiniu.storage.UploadManager;
import com.qiniu.util.Auth;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class OssConnectivityTester implements ConfigConnectivityTester {

    private static final int PROBE_FILE_SIZE = 1024;

    private static final String PROBE_DIRECTORY = "__right_hand_probe__";

    private static final String LOCAL_PROFILE_PATH = "/profile";

    private static final byte[] PROBE_BYTES = new byte[PROBE_FILE_SIZE];

    @Override
    public String testKey() {
        return "oss";
    }

    @Override
    public ConfigTestResult test(ConfigTestRequest request) {
        Map<String, Object> payload = request.getPayload();
        String uploadMode = TesterPayloads.str(payload, "uploadMode", "oss").toLowerCase(Locale.ROOT);

        try {
            return switch (uploadMode) {
                case "cos" -> testCos(payload);
                case "qiniu" -> testQiniu(payload);
                case "local" -> testLocal(payload);
                case "oss" -> testOss(payload);
                default ->
                    ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.1"));
            };
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.config.test.tester.oss_connectivity_tester.1",
                    uploadMode,
                    e.getClass().getSimpleName()));
            return failWithDetails(
                    Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.2"),
                    e.getClass().getSimpleName());
        }
    }

    private ConfigTestResult testOss(Map<String, Object> payload) {
        String endpoint = TesterPayloads.str(payload, "endpoint");
        String accessKeyId = TesterPayloads.str(payload, "accessKeyId");
        String accessKeySecret = TesterPayloads.str(payload, "accessKeySecret");
        String bucketName = TesterPayloads.str(payload, "bucketName");
        String resourceDomain = resourceDomain(payload);

        if (StrUtil.hasBlank(accessKeyId, accessKeySecret)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.3"));
        }
        if (StrUtil.isBlank(bucketName)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.4"));
        }
        if (!isOfficialOssEndpoint(endpoint)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.5"));
        }
        if (!isHttpDomain(resourceDomain)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.6"));
        }

        String objectKey = buildProbeKey(TesterPayloads.str(payload, "prefix"));
        ClientBuilderConfiguration config = new ClientBuilderConfiguration();
        config.setConnectionTimeout(3000);
        config.setSocketTimeout(4000);
        config.setMaxErrorRetry(0);
        OSS client = new OSSClientBuilder().build(endpoint, accessKeyId, accessKeySecret, config);
        try {
            return probeCloudObject(
                    "OSS",
                    objectKey,
                    () -> client.putObject(bucketName, objectKey, new ByteArrayInputStream(PROBE_BYTES)),
                    () -> client.getObject(bucketName, objectKey).getObjectContent(),
                    () -> client.deleteObject(bucketName, objectKey));
        } finally {
            client.shutdown();
        }
    }

    private ConfigTestResult testCos(Map<String, Object> payload) {
        String region = TesterPayloads.str(payload, "cosRegion");
        String secretId = TesterPayloads.str(payload, "cosSecretId");
        String secretKey = TesterPayloads.str(payload, "cosSecretKey");
        String bucketName = TesterPayloads.str(payload, "cosBucketName");
        String resourceDomain = resourceDomain(payload);

        if (StrUtil.hasBlank(secretId, secretKey)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.7"));
        }
        if (StrUtil.hasBlank(region, bucketName)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.8"));
        }
        if (!isHttpDomain(resourceDomain)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.6"));
        }

        String objectKey = buildProbeKey(TesterPayloads.str(payload, "cosPrefix"));
        COSCredentials credentials = new BasicCOSCredentials(secretId, secretKey);
        ClientConfig config = new ClientConfig(new Region(region));
        config.setHttpProtocol(HttpProtocol.https);
        config.setConnectionTimeout(3000);
        config.setSocketTimeout(4000);
        config.setMaxErrorRetry(0);
        COSClient client = new COSClient(credentials, config);
        try {
            com.qcloud.cos.model.ObjectMetadata metadata = new com.qcloud.cos.model.ObjectMetadata();
            metadata.setContentLength(PROBE_BYTES.length);
            metadata.setContentType("application/octet-stream");
            return probeCloudObject(
                    "COS",
                    objectKey,
                    () -> client.putObject(bucketName, objectKey, new ByteArrayInputStream(PROBE_BYTES), metadata),
                    () -> client.getObject(bucketName, objectKey).getObjectContent(),
                    () -> client.deleteObject(bucketName, objectKey));
        } finally {
            client.shutdown();
        }
    }

    ConfigTestResult probeCloudObject(
            String provider, String objectKey, Runnable upload, Supplier<InputStream> download, Runnable delete) {
        String probeId = objectKey.substring(objectKey.lastIndexOf('/') + 1);
        try {
            upload.run();
        } catch (RuntimeException e) {
            ConfigTestResult result = cloudFailure(
                    provider,
                    "upload",
                    Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.9"),
                    probeId,
                    e);
            if (!(e instanceof OSSException) && !(e instanceof CosServiceException)) {
                return appendCleanupFailure(result, cleanupProbe(provider, probeId, delete));
            }
            return result;
        }

        ConfigTestResult readFailure = null;
        try (InputStream input = download.get()) {
            if (!Arrays.equals(PROBE_BYTES, input.readNBytes(PROBE_FILE_SIZE + 1))) {
                readFailure = failWithDetails(
                        Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.10", provider),
                        "stage=download; probe=" + probeId + "; error=content_mismatch");
            }
        } catch (IOException | RuntimeException e) {
            readFailure = cloudFailure(
                    provider,
                    "download",
                    Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.11"),
                    probeId,
                    e);
        }

        ConfigTestResult cleanupFailure = cleanupProbe(provider, probeId, delete);
        if (readFailure != null) {
            return appendCleanupFailure(readFailure, cleanupFailure);
        }
        if (cleanupFailure != null) {
            cleanupFailure.setMessage(
                    Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.12", provider));
            return cleanupFailure;
        }
        ConfigTestResult result = ConfigTestResult.ok(
                Messages.get("message.mgt.config.test.tester.oss_connectivity_tester.1", provider),
                provider.toLowerCase(Locale.ROOT));
        result.setDetails("write=ok; read=ok; delete=ok");
        return result;
    }

    private ConfigTestResult cleanupProbe(String provider, String probeId, Runnable delete) {
        try {
            delete.run();
            return null;
        } catch (RuntimeException e) {
            return cloudFailure(
                    provider,
                    "cleanup",
                    Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.13"),
                    probeId,
                    e);
        }
    }

    private ConfigTestResult appendCleanupFailure(ConfigTestResult failure, ConfigTestResult cleanupFailure) {
        if (cleanupFailure != null) {
            failure.setMessage(
                    Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.14", failure.getMessage()));
            failure.setDetails(failure.getDetails() + "\n" + cleanupFailure.getDetails());
        }
        return failure;
    }

    private ConfigTestResult cloudFailure(
            String provider, String stage, String action, String probeId, Exception error) {
        String code = null;
        String requestId = null;
        Integer status = null;
        if (error instanceof CosServiceException cosError) {
            code = cosError.getErrorCode();
            requestId = cosError.getRequestId();
            status = cosError.getStatusCode();
        } else if (error instanceof OSSException ossError) {
            code = ossError.getErrorCode();
            requestId = ossError.getRequestId();
        }
        code = safeDiagnostic(code);
        requestId = safeDiagnostic(requestId);
        String hint = switch (code) {
            case "InvalidAccessKeyId", "InvalidAccessKey", "SignatureDoesNotMatch", "InvalidSecurity" -> "请检查访问凭证";
            case "NoSuchBucket", "PermanentRedirect", "AuthorizationHeaderMalformed" -> "请检查存储桶名称与地域是否匹配";
            case "AccessDenied", "Forbidden" -> "请检查当前存储路径的" + action + "权限";
            default -> "请检查存储配置、" + action + "权限或网络";
        };
        log.warn(Messages.get(
                "log.mgt.config.test.tester.oss_connectivity_tester.2", provider, stage, probeId, code, requestId));
        String details = "stage=" + stage + "; probe=" + probeId + "; code=" + code + "; requestId=" + requestId
                + (status == null ? "" : "; status=" + status)
                + "; exception=" + error.getClass().getSimpleName();
        return failWithDetails(
                Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.15", provider, action, hint),
                details);
    }

    private String safeDiagnostic(String value) {
        return value != null && value.matches("[A-Za-z0-9+/=_.:-]{1,128}") ? value : "-";
    }

    private ConfigTestResult testQiniu(Map<String, Object> payload) {
        String accessKey = TesterPayloads.str(payload, "qiniuAccessKey");
        String secretKey = TesterPayloads.str(payload, "qiniuSecretKey");
        String bucketName = TesterPayloads.str(payload, "qiniuBucketName");
        String prefix = TesterPayloads.str(payload, "qiniuPrefix");
        String resourceDomain = resourceDomain(payload);

        if (StrUtil.hasBlank(accessKey, secretKey, bucketName, resourceDomain)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.16"));
        }
        if (!isHttpDomain(resourceDomain)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.17"));
        }

        String objectKey = buildProbeKey(prefix);
        String details =
                StrUtil.format("uploadMode=qiniu; bucketName={}; resourceAccessDomain={}", bucketName, resourceDomain);
        Configuration configuration = Configuration.create();
        Auth auth = Auth.create(accessKey, secretKey);
        UploadManager uploadManager = new UploadManager(configuration);
        BucketManager bucketManager = new BucketManager(auth, configuration);
        boolean uploaded = false;
        Response uploadResponse = null;
        Response deleteResponse = null;
        try {
            uploadResponse = uploadManager.put(PROBE_BYTES, objectKey, auth.uploadToken(bucketName));
            if (!uploadResponse.isOK()) {
                return failWithDetails(
                        Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.18"),
                        details + "; status=" + uploadResponse.statusCode);
            }
            uploaded = true;
            bucketManager.stat(bucketName, objectKey);
            deleteResponse = bucketManager.delete(bucketName, objectKey);
            if (!deleteResponse.isOK()) {
                return failWithDetails(
                        Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.19"),
                        details + "; status=" + deleteResponse.statusCode);
            }
            uploaded = false;
            return success("qiniu", details);
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.config.test.tester.oss_connectivity_tester.3",
                    bucketName,
                    e.getClass().getSimpleName()));
            return failWithDetails(
                    Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.20"),
                    details + "; " + e.getClass().getSimpleName());
        } finally {
            closeQiniuResponse(uploadResponse);
            closeQiniuResponse(deleteResponse);
            if (uploaded) {
                deleteQiniuProbe(bucketManager, bucketName, objectKey);
            }
        }
    }

    private ConfigTestResult testLocal(Map<String, Object> payload) {
        String resourceDomain = resourceDomain(payload);
        if (StrUtil.isBlank(resourceDomain)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.21"));
        }
        if (!isHttpDomain(resourceDomain)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.17"));
        }
        if (StrUtil.isNotBlank(resourceDomain) && domainPathEndsWith(resourceDomain, LOCAL_PROFILE_PATH)) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.22"));
        }

        if (StrUtil.isBlank(RightHandAppConfig.getProfile())) {
            return ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.23"));
        }
        String uploadPath = RightHandAppConfig.getUploadPath();
        String publicPrefix = StrUtil.isBlank(resourceDomain)
                ? LOCAL_PROFILE_PATH
                : StrUtil.removeSuffix(resourceDomain.trim(), "/") + LOCAL_PROFILE_PATH;
        String details = "uploadMode=local; uploadPath=" + uploadPath
                + "; resourceAccessDomain=" + (StrUtil.isBlank(resourceDomain) ? "<relative>" : resourceDomain)
                + "; publicPrefix=" + publicPrefix;
        File probeFile = null;
        try {
            File folder = new File(uploadPath, PROBE_DIRECTORY);
            if (!folder.exists() && !folder.mkdirs()) {
                return failWithDetails(
                        Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.24"),
                        details + "; mkdirs=false");
            }
            probeFile = new File(folder, IdUtil.fastSimpleUUID() + ".tmp");
            try (FileOutputStream outputStream = new FileOutputStream(probeFile)) {
                outputStream.write(PROBE_BYTES);
            }
            if (Files.size(probeFile.toPath()) != PROBE_FILE_SIZE) {
                return failWithDetails(
                        Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.25"),
                        details + "; size=false");
            }
            String probeUrl = publicPrefix + "/upload/" + PROBE_DIRECTORY + "/" + probeFile.getName();
            if (!canReadLocalProbe(probeUrl)) {
                return failWithDetails(
                        Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.26"),
                        details + "; publicRead=failed");
            }
            Files.delete(probeFile.toPath());
            probeFile = null;
            return success("local", details);
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.config.test.tester.oss_connectivity_tester.4",
                    uploadPath,
                    e.getClass().getSimpleName()));
            return failWithDetails(
                    Messages.get("error.mgt.config.test.tester.oss_connectivity_tester.24"),
                    details + "; " + e.getClass().getSimpleName());
        } finally {
            deleteLocalProbe(probeFile);
        }
    }

    private boolean canReadLocalProbe(String address) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(4000);
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return false;
            try (InputStream input = connection.getInputStream()) {
                return Arrays.equals(PROBE_BYTES, input.readNBytes(PROBE_FILE_SIZE + 1));
            }
        } catch (Exception e) {
            log.info(Messages.get(
                    "log.mgt.config.test.tester.oss_connectivity_tester.5",
                    e.getClass().getSimpleName()));
            return false;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String buildProbeKey(String prefix) {
        String key = PROBE_DIRECTORY + "/" + IdUtil.fastSimpleUUID() + ".bin";
        if (StrUtil.isBlank(prefix)) {
            return key;
        }
        return prefix + (prefix.endsWith("/") ? "" : "/") + key;
    }

    private String resourceDomain(Map<String, Object> payload) {
        String value = TesterPayloads.str(payload, "resourceAccessDomain");
        if (StrUtil.isNotBlank(value)) {
            return value;
        }
        value = TesterPayloads.str(payload, "cdnDomain");
        return StrUtil.isNotBlank(value) ? value : TesterPayloads.str(payload, "localDomain");
    }

    private boolean isHttpDomain(String value) {
        try {
            URI uri = URI.create(value.trim());
            return (Objects.equals("http", uri.getScheme()) || Objects.equals("https", uri.getScheme()))
                    && StrUtil.isNotBlank(uri.getHost())
                    && Objects.isNull(uri.getUserInfo())
                    && (StrUtil.isBlank(uri.getPath()) || "/".equals(uri.getPath()))
                    && Objects.isNull(uri.getQuery())
                    && Objects.isNull(uri.getFragment());
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isOfficialOssEndpoint(String value) {
        try {
            URI uri = URI.create(value.matches("(?i)^https?://.*") ? value.trim() : "https://" + value.trim());
            String host = StrUtil.blankToDefault(uri.getHost(), "").toLowerCase();
            return host.matches("^oss-[a-z0-9-]+(?:-internal|-intranet)?\\.aliyuncs\\.com$")
                    && Objects.isNull(uri.getUserInfo())
                    && uri.getPort() == -1
                    && (StrUtil.isBlank(uri.getPath()) || "/".equals(uri.getPath()))
                    && Objects.isNull(uri.getQuery())
                    && Objects.isNull(uri.getFragment());
        } catch (Exception e) {
            return false;
        }
    }

    private boolean domainPathEndsWith(String value, String expectedPath) {
        try {
            String path = StrUtil.removeSuffix(URI.create(value.trim()).getPath(), "/");
            return StrUtil.endWithIgnoreCase(path, expectedPath);
        } catch (Exception e) {
            return false;
        }
    }

    private ConfigTestResult success(String provider, String details) {
        ConfigTestResult result =
                ConfigTestResult.ok(Messages.get("message.mgt.config.test.tester.oss_connectivity_tester.2"), provider);
        result.setDetails(details + "; write=ok; stat=ok; delete=ok");
        return result;
    }

    private void deleteQiniuProbe(BucketManager bucketManager, String bucketName, String objectKey) {
        Response response = null;
        try {
            response = bucketManager.delete(bucketName, objectKey);
        } catch (Exception e) {
            log.warn(Messages.get("log.mgt.config.test.tester.oss_connectivity_tester.6", bucketName, objectKey));
        } finally {
            closeQiniuResponse(response);
        }
    }

    private void closeQiniuResponse(Response response) {
        if (Objects.nonNull(response)) {
            response.close();
        }
    }

    private void deleteLocalProbe(File file) {
        if (Objects.isNull(file) || !file.exists()) {
            return;
        }
        try {
            Files.deleteIfExists(file.toPath());
        } catch (Exception e) {
            log.warn(Messages.get("log.mgt.config.test.tester.oss_connectivity_tester.7", file.getAbsolutePath()));
        }
    }

    private ConfigTestResult failWithDetails(String message, String details) {
        ConfigTestResult result = ConfigTestResult.fail(message);
        result.setDetails(details);
        return result;
    }
}
