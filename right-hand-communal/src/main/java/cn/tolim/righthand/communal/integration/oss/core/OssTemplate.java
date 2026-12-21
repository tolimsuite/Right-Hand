package cn.tolim.righthand.communal.integration.oss.core;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.exception.OssException;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.integration.oss.vo.OssUploadLimitsVO;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.util.IdUtils;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.model.ObjectMetadata;
import com.aliyun.oss.model.PutObjectRequest;
import com.qcloud.cos.COSClient;
import com.qiniu.common.QiniuException;
import com.qiniu.http.Response;
import com.qiniu.storage.BucketManager;
import com.qiniu.storage.Configuration;
import com.qiniu.storage.UploadManager;
import com.qiniu.util.Auth;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FilenameUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Component
@RequiredArgsConstructor
public class OssTemplate {
    private static final int DEFAULT_EXPIRE_SECONDS = 3600;

    private static final int DEFAULT_FILE_NAME_LENGTH = 100;

    private static final String LOCAL_UPLOAD_DIR = "upload";

    @Autowired(required = false)
    private OSS ossClient;

    @Autowired(required = false)
    private COSClient cosClient;

    private final OssConfigManager ossConfigManager;

    private final Configuration qiniuConfiguration = Configuration.create();

    private final UploadManager qiniuUploadManager = new UploadManager(qiniuConfiguration);

    public String uploadToLocal(MultipartFile file, String customDir) {
        return uploadToLocal(file, customDir, true);
    }

    private String uploadToLocal(MultipartFile file, String customDir, boolean validateUpload) {
        if (validateUpload) {
            validateFile(file);
        }

        String safeCustomDir = sanitizeCustomDir(customDir);

        try {
            String extension = FilenameUtils.getExtension(file.getOriginalFilename());
            String fileName = generateFileName(extension);

            Path baseDir = Paths.get(RightHandAppConfig.getProfile(), LOCAL_UPLOAD_DIR)
                    .toAbsolutePath()
                    .normalize();
            Path dir = baseDir;
            if (StrUtil.isNotBlank(safeCustomDir)) {
                dir = dir.resolve(safeCustomDir);
            }
            dir = dir.resolve(DateUtils.datePath()).normalize();
            if (!dir.startsWith(baseDir)) {
                log.error(Messages.get("log.communal.integration.oss.core.oss_template.1", customDir, dir));
                throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.1"));
            }
            Files.createDirectories(dir);

            Path filePath = dir.resolve(fileName).normalize();
            if (!filePath.startsWith(baseDir)) {
                log.error(Messages.get("log.communal.integration.oss.core.oss_template.2", filePath));
                throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.1"));
            }
            file.transferTo(filePath.toFile());

            String relativePath = Constants.RESOURCE_PREFIX + "/" + LOCAL_UPLOAD_DIR + "/";
            if (StrUtil.isNotBlank(safeCustomDir)) {
                relativePath += safeCustomDir + "/";
            }
            relativePath += DateUtils.datePath() + "/" + fileName;

            return relativePath;
        } catch (OssException e) {
            throw e;
        } catch (IOException e) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.3", e.getMessage()), e);
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.2"));
        }
    }

    private String sanitizeCustomDir(String customDir) {
        if (StrUtil.isBlank(customDir)) {
            return null;
        }
        String trimmed = customDir.trim();
        if (trimmed.contains("..") || trimmed.contains("\\")) {
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.3"));
        }
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (trimmed.isEmpty()) {
            return null;
        }
        if (!trimmed.matches("[A-Za-z0-9_\\-./]+")) {
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.3"));
        }
        return trimmed;
    }

    public String uploadBytesToLocal(byte[] bytes, String fileName) {
        if (Objects.isNull(bytes) || bytes.length == 0) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.4"));
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
        }

        try {
            Path dir = Paths.get(RightHandAppConfig.getProfile(), LOCAL_UPLOAD_DIR, DateUtils.datePath());
            Files.createDirectories(dir);

            Path filePath = dir.resolve(fileName);
            Files.write(filePath, bytes);

            return Constants.RESOURCE_PREFIX + "/" + LOCAL_UPLOAD_DIR + "/" + DateUtils.datePath() + "/" + fileName;
        } catch (IOException e) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.5", e.getMessage()), e);
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.2"));
        }
    }

    private String normalizeLocalFileUrl(String fileUrl) {
        if (StrUtil.isBlank(fileUrl)) {
            return fileUrl;
        }
        OssProperties properties = ossConfigManager.getOssProperties();
        String localDomain = Objects.isNull(properties) ? null : properties.getLocalDomain();
        if (StrUtil.isBlank(localDomain)) {
            return fileUrl;
        }
        String domain = localDomain.endsWith("/") ? localDomain.substring(0, localDomain.length() - 1) : localDomain;
        if (fileUrl.length() > domain.length()
                && fileUrl.startsWith(domain)
                && fileUrl.charAt(domain.length()) == '/') {
            return fileUrl.substring(domain.length());
        }
        return fileUrl;
    }

    public String uploadToOss(MultipartFile file, String customDir) {
        return uploadToOss(file, customDir, true);
    }

    private String uploadToOss(MultipartFile file, String customDir, boolean validateUpload) {
        if (validateUpload) {
            validateFile(file);
        }

        OssProperties properties = ossConfigManager.getOssProperties();
        long startMs = System.currentTimeMillis();
        String objectKey = null;

        try {
            if (Objects.isNull(ossClient)) {
                log.error(Messages.get(
                        "log.communal.integration.oss.core.oss_template.6",
                        file.getOriginalFilename(),
                        file.getSize()));
                throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.5"));
            }

            String extension = FilenameUtils.getExtension(file.getOriginalFilename());
            String fileName = generateFileName(extension);
            objectKey = buildObjectKey(customDir, fileName, properties);

            log.info(Messages.get(
                    "log.communal.integration.oss.core.oss_template.7",
                    properties.getEndpoint(),
                    properties.getBucketName(),
                    objectKey,
                    file.getSize(),
                    file.getContentType()));

            InputStream inputStream = file.getInputStream();
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentLength(file.getSize());
            metadata.setContentType(file.getContentType());

            PutObjectRequest putObjectRequest =
                    new PutObjectRequest(properties.getBucketName(), objectKey, inputStream, metadata);

            ossClient.putObject(putObjectRequest);

            String url = getFileUrl(objectKey, properties);
            log.info(Messages.get(
                    "log.communal.integration.oss.core.oss_template.8",
                    objectKey,
                    url,
                    System.currentTimeMillis() - startMs));
            return url;
        } catch (IOException e) {
            log.error(
                    Messages.get(
                            "log.communal.integration.oss.core.oss_template.9",
                            file.getOriginalFilename(),
                            e.getMessage()),
                    e);
            throw new OssException(
                    Messages.get("error.application_core.platform.service.impl.admin_upload_service_impl.5"));
        } catch (OssException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.communal.integration.oss.core.oss_template.10",
                            properties.getEndpoint(),
                            properties.getBucketName(),
                            objectKey,
                            file.getSize(),
                            System.currentTimeMillis() - startMs,
                            e.getMessage()),
                    e);
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
        }
    }

    public String uploadBytesToOss(byte[] bytes, String fileName, String customDir) {
        if (Objects.isNull(bytes) || bytes.length == 0) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.11", fileName));
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
        }

        OssProperties properties = ossConfigManager.getOssProperties();

        if (Objects.isNull(ossClient)) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.12", fileName, bytes.length));
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.5"));
        }

        String extension = FilenameUtils.getExtension(fileName);
        String newFileName = generateFileName(extension);
        String objectKey = buildObjectKey(customDir, newFileName, properties);

        log.info(Messages.get(
                "log.communal.integration.oss.core.oss_template.13",
                properties.getEndpoint(),
                properties.getBucketName(),
                objectKey,
                bytes.length,
                getContentType(extension)));

        long startMs = System.currentTimeMillis();
        try {
            ByteArrayInputStream inputStream = new ByteArrayInputStream(bytes);
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentLength(bytes.length);
            metadata.setContentType(getContentType(extension));

            ossClient.putObject(properties.getBucketName(), objectKey, inputStream, metadata);

            String url = getFileUrl(objectKey, properties);
            log.info(Messages.get(
                    "log.communal.integration.oss.core.oss_template.14",
                    objectKey,
                    url,
                    System.currentTimeMillis() - startMs));
            return url;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.communal.integration.oss.core.oss_template.15",
                            properties.getEndpoint(),
                            properties.getBucketName(),
                            objectKey,
                            bytes.length,
                            System.currentTimeMillis() - startMs,
                            e.getMessage()),
                    e);
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
        }
    }

    public String uploadToCos(MultipartFile file, String customDir) {
        return uploadToCos(file, customDir, true);
    }

    private String uploadToCos(MultipartFile file, String customDir, boolean validateUpload) {
        if (validateUpload) {
            validateFile(file);
        }

        OssProperties properties = ossConfigManager.getOssProperties();
        long startMs = System.currentTimeMillis();
        String objectKey = null;

        try {
            if (Objects.isNull(cosClient)) {
                log.error(Messages.get(
                        "log.communal.integration.oss.core.oss_template.16",
                        file.getOriginalFilename(),
                        file.getSize()));
                throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.6"));
            }

            String extension = FilenameUtils.getExtension(file.getOriginalFilename());
            String fileName = generateFileName(extension);
            objectKey = buildObjectKey(customDir, fileName, properties.getCosPrefix());

            log.info(Messages.get(
                    "log.communal.integration.oss.core.oss_template.17",
                    properties.getCosRegion(),
                    properties.getCosBucketName(),
                    objectKey,
                    file.getSize(),
                    file.getContentType()));

            com.qcloud.cos.model.ObjectMetadata metadata = new com.qcloud.cos.model.ObjectMetadata();
            metadata.setContentLength(file.getSize());
            if (StrUtil.isNotBlank(file.getContentType())) {
                metadata.setContentType(file.getContentType());
            }

            com.qcloud.cos.model.PutObjectRequest putObjectRequest = new com.qcloud.cos.model.PutObjectRequest(
                    properties.getCosBucketName(), objectKey, file.getInputStream(), metadata);
            cosClient.putObject(putObjectRequest);

            String url = getFileUrl(objectKey, properties);
            log.info(Messages.get(
                    "log.communal.integration.oss.core.oss_template.18",
                    objectKey,
                    url,
                    System.currentTimeMillis() - startMs));
            return url;
        } catch (IOException e) {
            log.error(
                    Messages.get(
                            "log.communal.integration.oss.core.oss_template.19",
                            file.getOriginalFilename(),
                            e.getMessage()),
                    e);
            throw new OssException(
                    Messages.get("error.application_core.platform.service.impl.admin_upload_service_impl.5"));
        } catch (OssException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.communal.integration.oss.core.oss_template.20",
                            properties.getCosRegion(),
                            properties.getCosBucketName(),
                            objectKey,
                            file.getSize(),
                            System.currentTimeMillis() - startMs,
                            e.getMessage()),
                    e);
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
        }
    }

    public String uploadBytesToCos(byte[] bytes, String fileName, String customDir) {
        if (Objects.isNull(bytes) || bytes.length == 0) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.21", fileName));
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
        }

        OssProperties properties = ossConfigManager.getOssProperties();

        if (Objects.isNull(cosClient)) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.22", fileName, bytes.length));
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.6"));
        }

        String extension = FilenameUtils.getExtension(fileName);
        String newFileName = generateFileName(extension);
        String objectKey = buildObjectKey(customDir, newFileName, properties.getCosPrefix());

        log.info(Messages.get(
                "log.communal.integration.oss.core.oss_template.23",
                properties.getCosRegion(),
                properties.getCosBucketName(),
                objectKey,
                bytes.length,
                getContentType(extension)));

        long startMs = System.currentTimeMillis();
        try {
            ByteArrayInputStream inputStream = new ByteArrayInputStream(bytes);
            com.qcloud.cos.model.ObjectMetadata metadata = new com.qcloud.cos.model.ObjectMetadata();
            metadata.setContentLength(bytes.length);
            metadata.setContentType(getContentType(extension));

            com.qcloud.cos.model.PutObjectRequest putObjectRequest = new com.qcloud.cos.model.PutObjectRequest(
                    properties.getCosBucketName(), objectKey, inputStream, metadata);
            cosClient.putObject(putObjectRequest);

            String url = getFileUrl(objectKey, properties);
            log.info(Messages.get(
                    "log.communal.integration.oss.core.oss_template.24",
                    objectKey,
                    url,
                    System.currentTimeMillis() - startMs));
            return url;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.communal.integration.oss.core.oss_template.25",
                            properties.getCosRegion(),
                            properties.getCosBucketName(),
                            objectKey,
                            bytes.length,
                            System.currentTimeMillis() - startMs,
                            e.getMessage()),
                    e);
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
        }
    }

    public String uploadToQiniu(MultipartFile file, String customDir) {
        return uploadToQiniu(file, customDir, true);
    }

    private String uploadToQiniu(MultipartFile file, String customDir, boolean validateUpload) {
        if (validateUpload) {
            validateFile(file);
        }
        OssProperties properties = ossConfigManager.getOssProperties();
        validateQiniuConfig(properties);

        String extension = FilenameUtils.getExtension(file.getOriginalFilename());
        String objectKey = buildObjectKey(customDir, generateFileName(extension), properties.getQiniuPrefix());
        String contentType = StrUtil.blankToDefault(file.getContentType(), getContentType(extension));
        Auth auth = Auth.create(properties.getQiniuAccessKey(), properties.getQiniuSecretKey());
        String uploadToken = auth.uploadToken(properties.getQiniuBucketName());
        long startMs = System.currentTimeMillis();

        log.info(Messages.get(
                "log.communal.integration.oss.core.oss_template.26",
                properties.getQiniuBucketName(),
                objectKey,
                file.getSize(),
                contentType));
        Response response = null;
        try (InputStream inputStream = file.getInputStream()) {
            response = qiniuUploadManager.put(
                    inputStream, file.getSize(), objectKey, uploadToken, null, contentType, true);
            if (!response.isOK()) {
                log.error(Messages.get(
                        "log.communal.integration.oss.core.oss_template.27",
                        properties.getQiniuBucketName(),
                        objectKey,
                        response.statusCode));
                throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
            }
            String url = getFileUrl(objectKey, properties);
            log.info(Messages.get(
                    "log.communal.integration.oss.core.oss_template.28",
                    objectKey,
                    url,
                    System.currentTimeMillis() - startMs));
            return url;
        } catch (OssException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.communal.integration.oss.core.oss_template.29",
                            properties.getQiniuBucketName(),
                            objectKey,
                            System.currentTimeMillis() - startMs,
                            e.getMessage()),
                    e);
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
        } finally {
            closeQiniuResponse(response);
        }
    }

    public String uploadBytesToQiniu(byte[] bytes, String fileName, String customDir) {
        if (Objects.isNull(bytes) || bytes.length == 0) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.30", fileName));
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
        }

        OssProperties properties = ossConfigManager.getOssProperties();
        validateQiniuConfig(properties);
        String extension = FilenameUtils.getExtension(fileName);
        String objectKey = buildObjectKey(customDir, generateFileName(extension), properties.getQiniuPrefix());
        Auth auth = Auth.create(properties.getQiniuAccessKey(), properties.getQiniuSecretKey());
        String uploadToken = auth.uploadToken(properties.getQiniuBucketName());
        long startMs = System.currentTimeMillis();

        Response response = null;
        try {
            response = qiniuUploadManager.put(bytes, objectKey, uploadToken, null, getContentType(extension), true);
            if (!response.isOK()) {
                log.error(Messages.get(
                        "log.communal.integration.oss.core.oss_template.27",
                        properties.getQiniuBucketName(),
                        objectKey,
                        response.statusCode));
                throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
            }
            String url = getFileUrl(objectKey, properties);
            log.info(Messages.get(
                    "log.communal.integration.oss.core.oss_template.28",
                    objectKey,
                    url,
                    System.currentTimeMillis() - startMs));
            return url;
        } catch (OssException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.communal.integration.oss.core.oss_template.29",
                            properties.getQiniuBucketName(),
                            objectKey,
                            System.currentTimeMillis() - startMs,
                            e.getMessage()),
                    e);
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
        } finally {
            closeQiniuResponse(response);
        }
    }

    private void validateQiniuConfig(OssProperties properties) {
        if (Objects.isNull(properties)
                || StrUtil.hasBlank(
                        properties.getQiniuAccessKey(),
                        properties.getQiniuSecretKey(),
                        properties.getQiniuBucketName())) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.31"));
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.7"));
        }
    }

    public boolean deleteFromQiniu(String fileUrl) {
        if (StrUtil.isBlank(fileUrl)) {
            return false;
        }
        OssProperties properties = ossConfigManager.getOssProperties();
        try {
            validateQiniuConfig(properties);
            String objectKey = getObjectKeyFromUrl(fileUrl, properties);
            if (StrUtil.isBlank(objectKey)) {
                return false;
            }
            Auth auth = Auth.create(properties.getQiniuAccessKey(), properties.getQiniuSecretKey());
            BucketManager bucketManager = new BucketManager(auth, qiniuConfiguration);
            Response response = bucketManager.delete(properties.getQiniuBucketName(), objectKey);
            try {
                return response.isOK();
            } finally {
                closeQiniuResponse(response);
            }
        } catch (QiniuException e) {
            if (e.code() == 612) {
                log.info(Messages.get("log.communal.integration.oss.core.oss_template.32", fileUrl));
                return true;
            }
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.33", e.code(), e.error()), e);
            return false;
        } catch (Exception e) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.34", e.getMessage()), e);
            return false;
        }
    }

    private void closeQiniuResponse(Response response) {
        if (Objects.nonNull(response)) {
            response.close();
        }
    }

    public boolean deleteFromCos(String fileUrl) {
        if (StrUtil.isBlank(fileUrl) || Objects.isNull(cosClient)) {
            return false;
        }

        OssProperties properties = ossConfigManager.getOssProperties();

        try {
            String objectKey = getObjectKeyFromUrl(fileUrl, properties);
            if (StrUtil.isNotBlank(objectKey)) {
                cosClient.deleteObject(properties.getCosBucketName(), objectKey);
                return true;
            }
            return false;
        } catch (Exception e) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.35", e.getMessage()), e);
            return false;
        }
    }

    public boolean deleteFromOss(String fileUrl) {
        if (StrUtil.isBlank(fileUrl) || Objects.isNull(ossClient)) {
            return false;
        }

        OssProperties properties = ossConfigManager.getOssProperties();

        try {
            String objectKey = getObjectKeyFromUrl(fileUrl, properties);
            if (StrUtil.isNotBlank(objectKey)) {
                ossClient.deleteObject(properties.getBucketName(), objectKey);
                return true;
            }
            return false;
        } catch (Exception e) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.36", e.getMessage()), e);
            return false;
        }
    }

    public boolean deleteFromLocal(String fileUrl) {
        if (StrUtil.isBlank(fileUrl)) {
            return false;
        }

        try {
            String normalizedUrl = normalizeLocalFileUrl(fileUrl);
            if (!normalizedUrl.startsWith(Constants.RESOURCE_PREFIX)) {
                log.warn(Messages.get("log.communal.integration.oss.core.oss_template.37", fileUrl));
                return false;
            }
            if (normalizedUrl.contains("..")) {
                log.warn(Messages.get("log.communal.integration.oss.core.oss_template.38", fileUrl));
                return false;
            }
            Path baseDir =
                    Paths.get(RightHandAppConfig.getProfile()).toAbsolutePath().normalize();
            String localPath = RightHandAppConfig.getProfile() + normalizedUrl.replace(Constants.RESOURCE_PREFIX, "");
            Path filePath = Paths.get(localPath).toAbsolutePath().normalize();
            if (!filePath.startsWith(baseDir)) {
                log.warn(Messages.get("log.communal.integration.oss.core.oss_template.39", fileUrl, filePath));
                return false;
            }
            if (Files.exists(filePath)) {
                Files.delete(filePath);
                return true;
            }
            return true;
        } catch (Exception e) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.40", e.getMessage()), e);
            return false;
        }
    }

    public boolean isLocalFile(String fileUrl) {
        if (StrUtil.isBlank(fileUrl)) {
            return false;
        }
        String normalizedLocal = normalizeLocalFileUrl(fileUrl);
        return StrUtil.isNotBlank(normalizedLocal) && normalizedLocal.startsWith(Constants.RESOURCE_PREFIX);
    }

    public boolean deleteByUrl(String fileUrl) {
        if (StrUtil.isBlank(fileUrl)) {
            return true;
        }
        OssProperties properties = ossConfigManager.getOssProperties();
        String lower = fileUrl.toLowerCase();

        if (isLocalFile(fileUrl)) {
            return deleteFromLocal(fileUrl);
        }

        if (lower.contains(".aliyuncs.com")) {
            return deleteFromOss(fileUrl);
        }

        if (lower.contains(".myqcloud.com")) {
            return deleteFromCos(fileUrl);
        }

        if (lower.contains(".clouddn.com") || lower.contains(".qiniucdn.com") || lower.contains(".qiniuio.com")) {
            return deleteFromQiniu(fileUrl);
        }

        String cdn = Objects.isNull(properties) ? null : properties.getCdnDomain();
        if (StrUtil.isNotBlank(cdn) && fileUrl.startsWith(stripDomainTrailingSlash(cdn))) {
            String mode = properties.getUploadMode();
            if ("cos".equalsIgnoreCase(mode)) {
                return deleteFromCos(fileUrl);
            }
            if ("qiniu".equalsIgnoreCase(mode)) {
                return deleteFromQiniu(fileUrl);
            }
            return deleteFromOss(fileUrl);
        }

        return delete(fileUrl);
    }

    public boolean delete(String fileUrl) {
        OssProperties properties = ossConfigManager.getOssProperties();
        String mode = Objects.isNull(properties) ? "oss" : properties.getUploadMode();
        if ("local".equalsIgnoreCase(mode)) {
            return deleteFromLocal(fileUrl);
        }
        if ("cos".equalsIgnoreCase(mode)) {
            return deleteFromCos(fileUrl);
        }
        if ("qiniu".equalsIgnoreCase(mode)) {
            return deleteFromQiniu(fileUrl);
        }
        return deleteFromOss(fileUrl);
    }

    public String getSignedUrl(String fileUrl, int expireSeconds) {
        return generateSignedUrl(fileUrl, expireSeconds, 24 * 3600, false);
    }

    private String generateSignedUrl(
            String fileUrl, int expireSeconds, int maxExpireSeconds, boolean publicOssEndpoint) {
        OssProperties properties = ossConfigManager.getOssProperties();
        String mode = Objects.isNull(properties) ? "oss" : properties.getUploadMode();

        int clampedExpire;
        if (expireSeconds <= 0) {
            clampedExpire = DEFAULT_EXPIRE_SECONDS;
        } else if (expireSeconds > maxExpireSeconds) {
            log.warn(
                    Messages.get("log.communal.integration.oss.core.oss_template.41", expireSeconds, maxExpireSeconds));
            clampedExpire = maxExpireSeconds;
        } else {
            clampedExpire = expireSeconds;
        }

        if ("qiniu".equalsIgnoreCase(mode)) {
            try {
                validateQiniuConfig(properties);
                String objectKey = getObjectKeyFromUrl(fileUrl, properties);
                String resourceDomain = properties.getEffectiveResourceAccessDomain();
                if (StrUtil.isBlank(objectKey) || StrUtil.isBlank(resourceDomain)) {
                    return fileUrl;
                }
                String s3Url = QiniuS3ResourceUrlSigner.signIfSupported(
                        resourceDomain,
                        objectKey,
                        properties.getQiniuAccessKey(),
                        properties.getQiniuSecretKey(),
                        clampedExpire);
                if (s3Url != null) return s3Url;
                String baseUrl = stripDomainTrailingSlash(resourceDomain) + "/" + objectKey;
                Auth auth = Auth.create(properties.getQiniuAccessKey(), properties.getQiniuSecretKey());
                return auth.privateDownloadUrl(baseUrl, clampedExpire);
            } catch (Exception e) {
                log.warn(
                        "Qiniu resource signing failed, failureKind={}",
                        e.getClass().getSimpleName());
                return fileUrl;
            }
        }

        if ("cos".equalsIgnoreCase(mode)) {
            if (Objects.isNull(cosClient)) {
                return fileUrl;
            }
            try {
                String objectKey = getObjectKeyFromUrl(fileUrl, properties);
                if (StrUtil.isNotBlank(objectKey)) {
                    Date expiration = new Date(System.currentTimeMillis() + clampedExpire * 1000L);
                    URL url = cosClient.generatePresignedUrl(properties.getCosBucketName(), objectKey, expiration);
                    return url.toString();
                }
                return fileUrl;
            } catch (Exception e) {
                log.error(Messages.get("log.communal.integration.oss.core.oss_template.42", e.getMessage()), e);
                return fileUrl;
            }
        }

        if (Objects.isNull(ossClient)) {
            return fileUrl;
        }

        try {
            String objectKey = getObjectKeyFromUrl(fileUrl, properties);
            if (StrUtil.isNotBlank(objectKey)) {
                Date expiration = new Date(System.currentTimeMillis() + clampedExpire * 1000L);
                URL url = publicOssEndpoint
                        ? generatePublicOssPresignedUrl(properties, objectKey, expiration)
                        : ossClient.generatePresignedUrl(properties.getBucketName(), objectKey, expiration);
                return url.toString();
            }
            return fileUrl;
        } catch (Exception e) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.43", e.getMessage()), e);
            return fileUrl;
        }
    }

    public String getModelSignedUrl(String fileUrl) {
        if (StrUtil.isBlank(fileUrl)) {
            return fileUrl;
        }
        OssProperties properties = ossConfigManager.getOssProperties();
        if (!isManagedResourceUrl(fileUrl, properties)) {
            return fileUrl;
        }
        String mode = StrUtil.blankToDefault(properties.getUploadMode(), "local");
        if ("local".equalsIgnoreCase(mode)) {
            return toResourceAccessUrl(fileUrl, properties);
        }
        int hours = Objects.isNull(properties.getModelSignedUrlExpireHours())
                ? 72
                : Math.max(1, Math.min(168, properties.getModelSignedUrlExpireHours()));
        String signed = generateSignedUrl(fileUrl, hours * 3600, 168 * 3600, true);
        if (StrUtil.isBlank(signed) || Objects.equals(signed, fileUrl)) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.44", mode, fileUrl));
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.8"));
        }
        return signed;
    }

    public boolean isManagedResourceUrl(String fileUrl) {
        return isManagedResourceUrl(fileUrl, ossConfigManager.getOssProperties());
    }

    private boolean isManagedResourceUrl(String fileUrl, OssProperties properties) {
        if (StrUtil.isBlank(fileUrl) || Objects.isNull(properties)) {
            return false;
        }
        if (fileUrl.startsWith("/")) {
            return isManagedStoragePath(fileUrl);
        }
        String resourceDomain = stripDomainTrailingSlash(properties.getEffectiveResourceAccessDomain());
        if (StrUtil.isNotBlank(resourceDomain) && fileUrl.startsWith(resourceDomain + "/")) {
            return true;
        }
        String mode = properties.getUploadMode();
        if ("cos".equalsIgnoreCase(mode)) {
            return urlHostEquals(
                    fileUrl, properties.getCosBucketName() + ".cos." + properties.getCosRegion() + ".myqcloud.com");
        }
        if ("oss".equalsIgnoreCase(mode)) {
            String endpoint = normalizeOssEndpoint(properties.getEndpoint());
            return urlHostEquals(fileUrl, properties.getBucketName() + "." + endpoint)
                    || urlHostEquals(fileUrl, properties.getBucketName() + "." + toPublicOssEndpoint(endpoint));
        }
        return false;
    }

    public static boolean isManagedStoragePath(String value) {
        if (value == null
                || value.length() < 2
                || !value.startsWith("/")
                || value.startsWith("//")
                || value.contains("..")
                || value.contains("\\")
                || value.contains("?")
                || value.contains("#")
                || value.chars().anyMatch(Character::isISOControl)) {
            return false;
        }
        try {
            String path = URI.create(value).getPath();
            return path != null
                    && path.length() > 1
                    && !path.startsWith("//")
                    && !path.contains("\\")
                    && !path.contains("..")
                    && path.chars().noneMatch(Character::isISOControl);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private boolean urlHostEquals(String fileUrl, String expectedHost) {
        try {
            URI uri = URI.create(fileUrl);
            return StrUtil.equalsIgnoreCase(uri.getHost(), expectedHost)
                    && StrUtil.isNotBlank(uri.getPath())
                    && !"/".equals(uri.getPath());
        } catch (Exception e) {
            return false;
        }
    }

    private String toResourceAccessUrl(String fileUrl, OssProperties properties) {
        if (!fileUrl.startsWith("/")) {
            return fileUrl;
        }
        String domain = stripDomainTrailingSlash(properties.getEffectiveResourceAccessDomain());
        if (StrUtil.isBlank(domain)) {
            return fileUrl;
        }
        if (domain.endsWith("/profile") && fileUrl.startsWith("/profile/")) {
            return domain + fileUrl.substring("/profile".length());
        }
        return domain + fileUrl;
    }

    private URL generatePublicOssPresignedUrl(OssProperties properties, String objectKey, Date expiration) {
        String configuredEndpoint = normalizeOssEndpoint(properties.getEndpoint());
        String publicEndpoint = toPublicOssEndpoint(configuredEndpoint);
        if (StrUtil.equalsIgnoreCase(configuredEndpoint, publicEndpoint)) {
            return ossClient.generatePresignedUrl(properties.getBucketName(), objectKey, expiration);
        }
        OSS publicClient = new OSSClientBuilder()
                .build(publicEndpoint, properties.getAccessKeyId(), properties.getAccessKeySecret());
        try {
            return publicClient.generatePresignedUrl(properties.getBucketName(), objectKey, expiration);
        } finally {
            publicClient.shutdown();
        }
    }

    private String normalizeOssEndpoint(String endpoint) {
        return StrUtil.removeSuffix(StrUtil.blankToDefault(endpoint, "").trim().replaceFirst("(?i)^https?://", ""), "/")
                .toLowerCase(java.util.Locale.ROOT);
    }

    private String toPublicOssEndpoint(String endpoint) {
        String normalized = normalizeOssEndpoint(endpoint);
        int firstDot = normalized.indexOf('.');
        if (firstDot < 0) {
            return normalized.replace("-internal", "").replace("-intranet", "");
        }
        String regionHost =
                normalized.substring(0, firstDot).replace("-internal", "").replace("-intranet", "");
        return regionHost + normalized.substring(firstDot);
    }

    public void refresh() {
        ossConfigManager.refresh();
        log.info(Messages.get("log.communal.integration.oss.core.oss_template.45"));
    }

    public Map<String, String> getCurrentConfig() {
        return ossConfigManager.getCurrentConfig();
    }

    public OssUploadLimitsVO getUploadLimits() {
        OssUploadLimitsVO vo = new OssUploadLimitsVO();
        OssProperties properties = ossConfigManager.getOssProperties();
        if (Objects.isNull(properties)) {
            return vo;
        }
        Long maxFileSize = properties.getMaxFileSize();
        vo.setGlobalMaxSizeMb(Objects.isNull(maxFileSize) ? 0L : maxFileSize / 1024 / 1024);
        vo.setGlobalAllowedExtensions(properties.getAllowedExtensions());
        List<OssProperties.UploadTypeLimit> limits = properties.getUploadTypeLimits();
        if (limits != null && !limits.isEmpty()) {
            List<OssUploadLimitsVO.TypeLimit> typeLimits = new ArrayList<>(limits.size());
            for (OssProperties.UploadTypeLimit limit : limits) {
                OssUploadLimitsVO.TypeLimit item = new OssUploadLimitsVO.TypeLimit();
                item.setName(limit.getName());
                item.setMaxSizeMb(limit.getMaxSizeMb());
                item.setExtensions(new ArrayList<>(limit.getExtensions()));
                typeLimits.add(item);
            }
            vo.setTypeLimits(typeLimits);
        }
        return vo;
    }

    public OssProperties getProperties() {
        return ossConfigManager.getOssProperties();
    }

    public boolean isAllowedExtension(String extension) {
        if (StrUtil.isBlank(extension)) {
            return false;
        }

        OssProperties properties = ossConfigManager.getOssProperties();

        List<OssProperties.UploadTypeLimit> limits =
                Objects.isNull(properties) ? null : properties.getUploadTypeLimits();
        if (limits != null && !limits.isEmpty()) {
            String extLower = extension.toLowerCase();
            for (OssProperties.UploadTypeLimit limit : limits) {
                if (limit.getExtensions().contains(extLower)) {
                    return true;
                }
            }
            return false;
        }

        String allowed = properties.getAllowedExtensions();
        if (StrUtil.isBlank(allowed)) {
            return true;
        }

        List<String> allowedList = Arrays.asList(allowed.toLowerCase().split(","));
        return allowedList.contains(extension.toLowerCase());
    }

    public String upload(MultipartFile file, String customDir) {
        OssProperties properties = ossConfigManager.getOssProperties();
        String mode = Objects.isNull(properties) ? "oss" : properties.getUploadMode();
        if ("local".equalsIgnoreCase(mode)) {
            return uploadToLocal(file, customDir);
        }
        if ("cos".equalsIgnoreCase(mode)) {
            return uploadToCos(file, customDir);
        }
        if ("qiniu".equalsIgnoreCase(mode)) {
            return uploadToQiniu(file, customDir);
        }
        return uploadToOss(file, customDir);
    }

    public String uploadSystemGeneratedFile(MultipartFile file, String customDir) {
        if (Objects.isNull(file) || file.isEmpty()) {
            log.error(Messages.get(
                    "log.communal.integration.oss.core.oss_template.46",
                    Objects.isNull(file) ? null : file.getOriginalFilename()));
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.4"));
        }
        OssProperties properties = ossConfigManager.getOssProperties();
        String mode = Objects.isNull(properties) ? "local" : properties.getUploadMode();
        if ("local".equalsIgnoreCase(mode)) {
            return uploadToLocal(file, customDir, false);
        }
        if ("cos".equalsIgnoreCase(mode)) {
            return uploadToCos(file, customDir, false);
        }
        if ("qiniu".equalsIgnoreCase(mode)) {
            return uploadToQiniu(file, customDir, false);
        }
        return uploadToOss(file, customDir, false);
    }

    public String uploadBytes(byte[] bytes, String fileName, String customDir) {
        OssProperties properties = ossConfigManager.getOssProperties();
        String mode = Objects.isNull(properties) ? "oss" : properties.getUploadMode();
        if ("local".equalsIgnoreCase(mode)) {
            String ext = FilenameUtils.getExtension(fileName);
            String safeName = StrUtil.isNotBlank(ext) ? generateFileName(ext) : IdUtils.fastSimpleUUID() + ".bin";
            return uploadBytesToLocal(bytes, safeName);
        }
        if ("cos".equalsIgnoreCase(mode)) {
            return uploadBytesToCos(bytes, fileName, customDir);
        }
        if ("qiniu".equalsIgnoreCase(mode)) {
            return uploadBytesToQiniu(bytes, fileName, customDir);
        }
        return uploadBytesToOss(bytes, fileName, customDir);
    }

    public record ManagedWrite(String location, String identity) {}

    public ManagedWrite planManagedWrite(String fileId, String extension) {
        return planManagedWrite(ossConfigManager.getOssProperties(), fileId, extension);
    }

    private ManagedWrite planManagedWrite(OssProperties p, String fileId, String extension) {
        if (fileId == null
                || !fileId.matches("[a-f0-9]{32}")
                || extension == null
                || !extension.matches("[a-zA-Z0-9]{1,8}"))
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.9"));
        String mode =
                p == null ? "local" : Objects.toString(p.getUploadMode(), "oss").toLowerCase(java.util.Locale.ROOT);
        String prefix = p == null
                ? ""
                : switch (mode) {
                    case "cos" -> p.getCosPrefix();
                    case "qiniu" -> p.getQiniuPrefix();
                    default -> p.getPrefix();
                };
        String key = "publication-managed/" + fileId + "/content." + extension.toLowerCase(java.util.Locale.ROOT);
        String location = "local".equals(mode)
                ? "/profile/" + key
                : "/" + (StrUtil.isBlank(prefix) ? "" : prefix.replaceAll("^/+|/+$", "") + "/") + key;
        String target = "local".equals(mode)
                ? Path.of(RightHandAppConfig.getProfile())
                        .toAbsolutePath()
                        .normalize()
                        .toString()
                : p == null
                        ? ""
                        : switch (mode) {
                            case "cos" -> p.getCosBucketName() + ":" + p.getCosRegion();
                            case "qiniu" -> p.getQiniuBucketName();
                            default -> p.getBucketName() + ":" + p.getEndpoint();
                        };
        String identity = cn.hutool.crypto.digest.DigestUtil.sha256Hex(
                mode + ":" + target + ":" + location.substring(0, location.indexOf(fileId)));
        return new ManagedWrite(location, identity);
    }

    public void writeManaged(ManagedWrite planned, String fileId, String extension, byte[] bytes) {
        OssProperties p = ossConfigManager.getOssProperties();
        ManagedWrite current = planManagedWrite(p, fileId, extension);
        if (!current.equals(planned) || bytes == null || bytes.length == 0)
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.10"));
        String mode =
                p == null ? "local" : Objects.toString(p.getUploadMode(), "oss").toLowerCase(java.util.Locale.ROOT);
        String key = planned.location().substring(1);
        try {
            switch (mode) {
                case "local" -> {
                    Path base = Path.of(RightHandAppConfig.getProfile())
                            .toAbsolutePath()
                            .normalize();
                    Path file = base.resolve(planned.location().substring("/profile/".length()))
                            .normalize();
                    if (!file.startsWith(base)) throw new IOException("invalid managed path");
                    Files.createDirectories(file.getParent());
                    Files.write(file, bytes);
                }
                case "cos" -> {
                    if (cosClient == null) throw new IOException("COS unavailable");
                    com.qcloud.cos.model.ObjectMetadata m = new com.qcloud.cos.model.ObjectMetadata();
                    m.setContentLength(bytes.length);
                    m.setContentType(getContentType(extension));
                    cosClient.putObject(p.getCosBucketName(), key, new ByteArrayInputStream(bytes), m);
                }
                case "qiniu" -> {
                    validateQiniuConfig(p);
                    Response response = qiniuUploadManager.put(
                            bytes,
                            key,
                            Auth.create(p.getQiniuAccessKey(), p.getQiniuSecretKey())
                                    .uploadToken(p.getQiniuBucketName()),
                            null,
                            getContentType(extension),
                            true);
                    try {
                        if (!response.isOK()) throw new IOException("upload failed");
                    } finally {
                        closeQiniuResponse(response);
                    }
                }
                default -> {
                    if (ossClient == null) throw new IOException("OSS unavailable");
                    ObjectMetadata m = new ObjectMetadata();
                    m.setContentLength(bytes.length);
                    m.setContentType(getContentType(extension));
                    ossClient.putObject(p.getBucketName(), key, new ByteArrayInputStream(bytes), m);
                }
            }
        } catch (Exception ex) {
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.2"));
        }
    }

    public boolean deleteManaged(ManagedWrite planned, String fileId, String extension) {
        OssProperties p = ossConfigManager.getOssProperties();
        if (!planManagedWrite(p, fileId, extension).equals(planned))
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.11"));
        String
                mode =
                        p == null
                                ? "local"
                                : Objects.toString(p.getUploadMode(), "oss").toLowerCase(java.util.Locale.ROOT),
                key = planned.location().substring(1);
        try {
            switch (mode) {
                case "local" -> {
                    Path base = Path.of(RightHandAppConfig.getProfile())
                            .toAbsolutePath()
                            .normalize();
                    Path file = base.resolve(planned.location().substring("/profile/".length()))
                            .normalize();
                    if (!file.startsWith(base)) throw new IOException("invalid managed path");
                    Files.deleteIfExists(file);
                }
                case "cos" -> {
                    if (cosClient == null) throw new IOException("COS unavailable");
                    cosClient.deleteObject(p.getCosBucketName(), key);
                }
                case "qiniu" ->
                    new BucketManager(Auth.create(p.getQiniuAccessKey(), p.getQiniuSecretKey()), qiniuConfiguration)
                            .delete(p.getQiniuBucketName(), key);
                default -> {
                    if (ossClient == null) throw new IOException("OSS unavailable");
                    ossClient.deleteObject(p.getBucketName(), key);
                }
            }
            return true;
        } catch (QiniuException ex) {
            return ex.response != null && ex.response.statusCode == 612;
        } catch (Exception ex) {
            return false;
        }
    }

    public void validate(MultipartFile file) {
        validateFile(file);
    }

    private void validateFile(MultipartFile file) {
        if (Objects.isNull(file) || file.isEmpty()) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.47"));
            throw new OssException(
                    Messages.get("error.application_core.platform.service.impl.admin_upload_service_impl.3"));
        }

        String originalFilename = file.getOriginalFilename();
        if (StrUtil.isNotBlank(originalFilename) && originalFilename.length() > DEFAULT_FILE_NAME_LENGTH) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.48", originalFilename.length()));
            throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.12"));
        }

        String extension = FilenameUtils.getExtension(originalFilename);
        if (!isAllowedExtension(extension)) {
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.49", extension));
            throw new OssException(
                    Messages.get("error.application_core.platform.service.impl.admin_upload_service_impl.4"));
        }

        OssProperties properties = ossConfigManager.getOssProperties();
        long fileSize = file.getSize();

        List<OssProperties.UploadTypeLimit> limits =
                Objects.isNull(properties) ? null : properties.getUploadTypeLimits();
        if (limits != null && !limits.isEmpty()) {
            String extLower = StrUtil.isBlank(extension) ? "" : extension.toLowerCase();
            for (OssProperties.UploadTypeLimit limit : limits) {
                if (limit.getExtensions().contains(extLower)) {
                    if (fileSize > limit.getMaxBytes()) {
                        log.error(Messages.get(
                                "log.communal.integration.oss.core.oss_template.50",
                                limit.getName(),
                                fileSize,
                                limit.getMaxBytes()));
                        throw new OssException(Messages.get("error.communal.integration.oss.core.oss_template.13"));
                    }
                    return;
                }
            }
            log.error(Messages.get("log.communal.integration.oss.core.oss_template.49", extension));
            throw new OssException(
                    Messages.get("error.application_core.platform.service.impl.admin_upload_service_impl.4"));
        }

        if (fileSize > properties.getMaxFileSize()) {
            log.error(Messages.get(
                    "log.communal.integration.oss.core.oss_template.51", fileSize, properties.getMaxFileSize()));
            throw new OssException(
                    Messages.get("error.application_core.script.service.impl.user_script_business_service_impl.6"));
        }
    }

    private String generateFileName(String extension) {
        return IdUtils.fastSimpleUUID() + "." + extension;
    }

    private String buildObjectKey(String customDir, String fileName, OssProperties properties) {
        return buildObjectKey(customDir, fileName, properties.getPrefix());
    }

    private String buildObjectKey(String customDir, String fileName, String prefix) {
        String safeCustomDir = sanitizeCustomDir(customDir);
        StringBuilder keyBuilder = new StringBuilder();

        if (StrUtil.isNotBlank(prefix)) {
            keyBuilder.append(prefix);
            if (!prefix.endsWith("/")) {
                keyBuilder.append("/");
            }
        }

        if (StrUtil.isNotBlank(safeCustomDir)) {
            keyBuilder.append(safeCustomDir).append("/");
        }

        keyBuilder.append(DateUtils.datePath()).append("/");

        keyBuilder.append(fileName);

        return keyBuilder.toString();
    }

    private String getFileUrl(String objectKey, OssProperties properties) {
        return objectKey.startsWith("/") ? objectKey : "/" + objectKey;
    }

    private String stripDomainTrailingSlash(String domain) {
        if (StrUtil.isBlank(domain)) {
            return domain;
        }
        String d = domain.trim();
        while (d.endsWith("/")) {
            d = d.substring(0, d.length() - 1);
        }
        return d;
    }

    private String getObjectKeyFromUrl(String fileUrl, OssProperties properties) {
        if (StrUtil.isBlank(fileUrl)) return null;
        try {
            URI resource = URI.create(fileUrl);
            String path = resource.getPath();
            if (StrUtil.isBlank(path) || !path.startsWith("/")) return null;
            String scheme = resource.getScheme();
            if (scheme != null && !"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) return null;
            String domain = properties.getEffectiveCdnDomain();
            if (scheme != null && StrUtil.isNotBlank(domain)) {
                URI base = URI.create(domain);
                String basePath = base.getPath();
                if (Objects.equals(resource.getHost(), base.getHost())
                        && StrUtil.isNotBlank(basePath)
                        && !"/".equals(basePath)) {
                    while (basePath.endsWith("/")) basePath = basePath.substring(0, basePath.length() - 1);
                    if (path.startsWith(basePath + "/")) path = path.substring(basePath.length());
                }
            }
            return path.length() > 1 ? path.substring(1) : null;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private String getContentType(String extension) {
        if (StrUtil.isBlank(extension)) {
            return "application/octet-stream";
        }

        String ext = extension.toLowerCase();
        if (Objects.equals(ext, "png")) {
            return "image/png";
        }
        if (Objects.equals(ext, "jpg") || Objects.equals(ext, "jpeg")) {
            return "image/jpeg";
        }
        if (Objects.equals(ext, "gif")) {
            return "image/gif";
        }
        if (Objects.equals(ext, "bmp")) {
            return "image/bmp";
        }
        if (Objects.equals(ext, "webp")) {
            return "image/webp";
        }
        if (Objects.equals(ext, "pdf")) {
            return "application/pdf";
        }
        if (Objects.equals(ext, "mp4") || Objects.equals(ext, "m4v")) {
            return "video/mp4";
        }
        if (Objects.equals(ext, "mov")) {
            return "video/quicktime";
        }
        if (Objects.equals(ext, "webm")) {
            return "video/webm";
        }
        if (Objects.equals(ext, "mp3")) {
            return "audio/mpeg";
        }
        if (Objects.equals(ext, "wav")) {
            return "audio/wav";
        }
        return "application/octet-stream";
    }
}
