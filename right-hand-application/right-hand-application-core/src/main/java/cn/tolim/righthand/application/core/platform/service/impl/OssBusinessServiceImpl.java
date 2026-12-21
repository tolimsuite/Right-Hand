package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.tolim.righthand.application.core.platform.domain.dto.OssUploadResponse;
import cn.tolim.righthand.application.core.platform.moderation.UserImageUploadModerationGuard;
import cn.tolim.righthand.application.core.platform.service.IOssBusinessService;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.exception.OssException;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class OssBusinessServiceImpl implements IOssBusinessService {
    private static final int DEFAULT_MAX_BATCH_COUNT = 3;

    private final OssTemplate ossTemplate;

    private final MediaUrlResolver mediaUrlResolver;

    private final UserImageUploadModerationGuard imageModerationGuard;

    @Override
    public List<OssUploadResponse> uploadList(List<MultipartFile> files, String customDir) {
        if (CollectionUtil.isEmpty(files)) {
            log.error(Messages.get("log.application_core.platform.service.impl.oss_business_service_impl.1"));
            throw new OssException(
                    Messages.get("error.application_core.platform.service.impl.admin_upload_service_impl.1"));
        }

        int maxBatchCount = resolveMaxBatchCount();
        if (files.size() > maxBatchCount) {
            log.error(Messages.get(
                    "log.application_core.platform.service.impl.oss_business_service_impl.2",
                    files.size(),
                    maxBatchCount));
            throw new OssException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.14"));
        }

        for (MultipartFile file : files) {
            if (Objects.isNull(file) || file.isEmpty()) {
                log.error(Messages.get("log.application_core.platform.service.impl.oss_business_service_impl.3"));
                throw new OssException(
                        Messages.get("error.application_core.platform.service.impl.admin_upload_service_impl.3"));
            }
            ossTemplate.validate(file);
            if (!imageModerationGuard.shouldModerate(file.getOriginalFilename())) {
                continue;
            }
            byte[] bytes;
            try {
                bytes = file.getBytes();
            } catch (IOException e) {
                log.error(
                        Messages.get(
                                "log.application_core.platform.service.impl.oss_business_service_impl.4",
                                file.getOriginalFilename()),
                        e);
                throw new OssException(
                        Messages.get("error.application_core.platform.service.impl.admin_upload_service_impl.5"));
            }
            imageModerationGuard.checkBytesOrThrow(
                    bytes, file.getOriginalFilename(), "oss_upload", currentUserIdOrNull());
        }

        List<OssUploadResponse> responses = new ArrayList<>(files.size());
        try {
            for (MultipartFile file : files) {
                String originalFileName = file.getOriginalFilename();
                long fileSize = file.getSize();
                String url = ossTemplate.upload(file, customDir);
                String fullUrl = mediaUrlResolver.toFullUrl(url);
                responses.add(new OssUploadResponse(fullUrl, extractFileName(url), originalFileName, fileSize));
            }
        } catch (RuntimeException error) {
            deleteListByUrl(responses.stream().map(OssUploadResponse::getUrl).toList());
            throw error;
        }
        return responses;
    }

    @Override
    public void deleteListByUrl(List<String> fileUrls) {
        if (CollectionUtil.isEmpty(fileUrls)) return;
        for (String fileUrl : fileUrls) {
            try {
                if (!ossTemplate.deleteByUrl(fileUrl))
                    log.warn(Messages.get("log.application_core.platform.service.impl.oss_business_service_impl.5"));
            } catch (RuntimeException error) {
                log.warn(Messages.get(
                        "log.application_core.platform.service.impl.oss_business_service_impl.6",
                        error.getClass().getSimpleName()));
            }
        }
    }

    private int resolveMaxBatchCount() {
        OssProperties properties = ossTemplate.getProperties();
        if (Objects.isNull(properties)
                || Objects.isNull(properties.getMaxBatchCount())
                || properties.getMaxBatchCount() <= 0) {
            return DEFAULT_MAX_BATCH_COUNT;
        }
        return properties.getMaxBatchCount();
    }

    private Long currentUserIdOrNull() {
        try {
            return SecurityUtils.getUserId();
        } catch (Exception e) {
            return null;
        }
    }

    private String extractFileName(String url) {
        if (Objects.isNull(url)) {
            return "";
        }
        int lastSlash = url.lastIndexOf('/');
        if (lastSlash >= 0 && lastSlash < url.length() - 1) {
            return url.substring(lastSlash + 1);
        }
        return url;
    }
}
