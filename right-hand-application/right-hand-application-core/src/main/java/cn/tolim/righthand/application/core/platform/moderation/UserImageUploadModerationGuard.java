package cn.tolim.righthand.application.core.platform.moderation;

import cn.hutool.core.thread.ThreadUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandImageModerationLog;
import cn.tolim.righthand.application.core.platform.service.IRightHandImageModerationLogService;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.moderation.ImageModerationClient;
import cn.tolim.righthand.communal.moderation.ModerationDecider;
import cn.tolim.righthand.communal.moderation.ModerationDecision;
import cn.tolim.righthand.communal.moderation.ModerationRequest;
import cn.tolim.righthand.communal.moderation.ModerationResult;
import cn.tolim.righthand.communal.moderation.config.ImageModerationConfigManager;
import cn.tolim.righthand.communal.moderation.fetch.ImageBytesFetcher;
import cn.tolim.righthand.communal.moderation.properties.ImageModerationProperties;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class UserImageUploadModerationGuard {
    private static final int MAX_DELETE_RETRY = 3;

    private static final String[] IMAGE_EXTENSIONS = {"jpg", "jpeg", "png", "webp", "gif", "bmp"};

    private static final String MSG_BLOCK = "图片违规，已拦截";

    private static final String MSG_SERVICE_UNAVAILABLE = "内容安全服务暂不可用，请稍后再试";

    private final ImageModerationClient imageModerationClient;

    private final ImageModerationConfigManager imageModerationConfigManager;

    private final ImageBytesFetcher imageBytesFetcher;

    private final IRightHandImageModerationLogService rightHandImageModerationLogService;

    private final OssTemplate ossTemplate;

    public void checkUploadedOrThrow(String fileUrl, String bizSource, Long userId) {
        if (SecurityUtils.isBackendUser()) {
            return;
        }
        ImageModerationProperties props = imageModerationConfigManager.getProperties();
        if (!isModerationActive(props)) {
            return;
        }
        if (!isImageFile(fileUrl)) {
            return;
        }

        long start = System.currentTimeMillis();
        ModerationResult result;
        try {
            ImageBytesFetcher.FetchOutcome outcome = imageBytesFetcher.resolve(fileUrl);
            ModerationRequest req = new ModerationRequest();
            req.setFileName(extractFileName(fileUrl));
            req.setBizSource(bizSource);
            req.setUserId(userId);
            if (outcome.isUseUrl()) {
                req.setFileUrl(outcome.getUrl());
            } else {
                req.setFileContent(outcome.getBytes());
            }
            result = imageModerationClient.moderate(req);
        } catch (RuntimeException e) {
            handleModerationError(props, fileUrl, bizSource, userId, start, e);
            return;
        }

        applyDecision(props, result, fileUrl, bizSource, userId, start, true);
    }

    public void checkBytesOrThrow(byte[] bytes, String fileName, String bizSource, Long userId) {
        if (SecurityUtils.isBackendUser()) {
            return;
        }
        ImageModerationProperties props = imageModerationConfigManager.getProperties();
        if (!isModerationActive(props)) {
            return;
        }
        if (!isImageFile(fileName)) {
            return;
        }
        if (Objects.isNull(bytes) || bytes.length == 0) {
            return;
        }

        long start = System.currentTimeMillis();
        ModerationResult result;
        try {
            ModerationRequest req = new ModerationRequest();
            req.setFileContent(bytes);
            req.setFileName(fileName);
            req.setBizSource(bizSource);
            req.setUserId(userId);
            result = imageModerationClient.moderate(req);
        } catch (RuntimeException e) {
            handleModerationError(props, null, bizSource, userId, start, e);
            return;
        }

        applyDecision(props, result, null, bizSource, userId, start, false);
    }

    private void applyDecision(
            ImageModerationProperties props,
            ModerationResult result,
            String fileUrl,
            String bizSource,
            Long userId,
            long start,
            boolean afterUpload) {
        ModerationDecision decision = ModerationDecider.decide(result, props);
        long elapsed = System.currentTimeMillis() - start;

        if (decision == ModerationDecision.BLOCK) {
            if (afterUpload) {
                asyncDeleteWithRetry(fileUrl);
            }
            recordLog(result, ModerationDecision.BLOCK.name(), fileUrl, bizSource, userId, elapsed, null);
            log.error(Messages.get(
                    "log.application_core.platform.moderation.user_image_upload_moderation_guard.1",
                    bizSource,
                    userId,
                    Objects.isNull(result) ? null : result.getLabel()));
            throw new ServiceException(MSG_BLOCK);
        }

        if (decision == ModerationDecision.REVIEW) {
            recordLog(result, ModerationDecision.REVIEW.name(), fileUrl, bizSource, userId, elapsed, null);
            return;
        }

        recordLog(result, ModerationDecision.PASS.name(), fileUrl, bizSource, userId, elapsed, null);
    }

    private void handleModerationError(
            ImageModerationProperties props, String fileUrl, String bizSource, Long userId, long start, Exception e) {
        long elapsed = System.currentTimeMillis() - start;
        log.error(
                Messages.get(
                        "log.application_core.platform.moderation.user_image_upload_moderation_guard.2",
                        bizSource,
                        userId,
                        e.getMessage()),
                e);

        String errorMsg = e.getMessage();
        boolean isImageFault = StrUtil.equalsAnyIgnoreCase(errorMsg, "图片格式异常", "图片下载失败", "图片内容为空", "图片过大", "缺少图片来源");

        if (isImageFault) {
            recordLog(null, ModerationDecision.BLOCK.name(), fileUrl, bizSource, userId, elapsed, errorMsg);
            throw new ServiceException(errorMsg);
        }

        recordLog(null, ModerationDecision.ERROR.name(), fileUrl, bizSource, userId, elapsed, errorMsg);

        boolean failOpen = Objects.nonNull(props) && props.isFailOpenOnError();
        if (failOpen) {
            return;
        }
        throw new ServiceException(MSG_SERVICE_UNAVAILABLE);
    }

    private void recordLog(
            ModerationResult result,
            String status,
            String fileUrl,
            String bizSource,
            Long userId,
            long elapsed,
            String errorMessage) {
        try {
            RightHandImageModerationLog logEntity = new RightHandImageModerationLog();
            logEntity.setUserId(userId);
            logEntity.setBizSource(bizSource);
            logEntity.setFileUrl(fileUrl);
            logEntity.setStatus(status);
            logEntity.setElapsedMs(elapsed);
            logEntity.setErrorMessage(truncate(errorMessage));
            if (Objects.nonNull(result)) {
                logEntity.setSuggestion(result.getSuggestion());
                logEntity.setLabel(result.getLabel());
                logEntity.setSubLabel(result.getSubLabel());
                logEntity.setScore(result.getScore());
                logEntity.setRequestId(result.getRequestId());
                logEntity.setFileMd5(result.getFileMd5());
            }
            rightHandImageModerationLogService.record(logEntity);
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.platform.moderation.user_image_upload_moderation_guard.3",
                            status,
                            userId,
                            ex.getMessage()),
                    ex);
        }
    }

    private void asyncDeleteWithRetry(String fileUrl) {
        if (StrUtil.isBlank(fileUrl)) {
            return;
        }
        ThreadUtil.execAsync(() -> {
            for (int i = 1; i <= MAX_DELETE_RETRY; i++) {
                try {
                    boolean deleted = ossTemplate.deleteByUrl(fileUrl);
                    if (deleted) {
                        return;
                    }
                    log.warn(Messages.get(
                            "log.application_core.platform.moderation.user_image_upload_moderation_guard.4",
                            i,
                            fileUrl));
                } catch (Exception e) {
                    log.error(
                            Messages.get(
                                    "log.application_core.platform.moderation.user_image_upload_moderation_guard.5",
                                    i,
                                    fileUrl,
                                    e.getMessage()),
                            e);
                }
            }
            log.error(Messages.get(
                    "log.application_core.platform.moderation.user_image_upload_moderation_guard.6", fileUrl));
        });
    }

    private boolean isModerationActive(ImageModerationProperties props) {
        if (Objects.isNull(props) || !props.isEnabled()) {
            return false;
        }
        return imageModerationClient.enabled();
    }

    public boolean shouldModerate(String fileNameOrUrl) {
        return isImageFile(fileNameOrUrl);
    }

    private boolean isImageFile(String fileNameOrUrl) {
        if (StrUtil.isBlank(fileNameOrUrl)) {
            return false;
        }
        String name = fileNameOrUrl;
        int queryIdx = name.indexOf('?');
        if (queryIdx > 0) {
            name = name.substring(0, queryIdx);
        }
        int dotIdx = name.lastIndexOf('.');
        if (dotIdx < 0 || dotIdx == name.length() - 1) {
            return false;
        }
        String ext = name.substring(dotIdx + 1).toLowerCase();
        return StrUtil.equalsAnyIgnoreCase(ext, IMAGE_EXTENSIONS);
    }

    private String extractFileName(String fileUrl) {
        if (StrUtil.isBlank(fileUrl)) {
            return null;
        }
        String name = fileUrl;
        int queryIdx = name.indexOf('?');
        if (queryIdx > 0) {
            name = name.substring(0, queryIdx);
        }
        int slashIdx = name.lastIndexOf('/');
        if (slashIdx >= 0 && slashIdx < name.length() - 1) {
            return name.substring(slashIdx + 1);
        }
        return name;
    }

    private String truncate(String message) {
        if (StrUtil.isBlank(message)) {
            return null;
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }
}
