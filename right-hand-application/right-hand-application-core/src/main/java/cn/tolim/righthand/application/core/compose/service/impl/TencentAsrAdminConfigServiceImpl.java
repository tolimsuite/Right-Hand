package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.config.TencentAsrConfigManager;
import cn.tolim.righthand.application.core.compose.config.TencentAsrProperties;
import cn.tolim.righthand.application.core.compose.domain.TimedSubtitleCue;
import cn.tolim.righthand.application.core.compose.dto.TencentAsrConfigUpdateCommand;
import cn.tolim.righthand.application.core.compose.dto.TencentAsrTestRequest;
import cn.tolim.righthand.application.core.compose.dto.TencentAsrTestResult;
import cn.tolim.righthand.application.core.compose.service.TencentAsrAdminConfigService;
import cn.tolim.righthand.application.core.media.dto.SpeechRecognitionResult;
import cn.tolim.righthand.application.core.media.provider.impl.TencentAsrSpeechRecognitionClient;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.exception.OssException;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FilenameUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class TencentAsrAdminConfigServiceImpl implements TencentAsrAdminConfigService {

    private static final String MASK_FLAG = "****";
    private static final int MIN_SENTENCE_LENGTH = 6;
    private static final int MAX_SENTENCE_LENGTH = 40;
    private static final int MIN_TIMEOUT_SECONDS = 30;
    private static final int MAX_TIMEOUT_SECONDS = 600;
    private static final int MIN_ATTEMPTS = 1;
    private static final int MAX_ATTEMPTS = 3;
    private static final long MAX_TEST_FILE_SIZE = 1024L * 1024L * 1024L;
    private static final String TEST_UPLOAD_DIR = "asr-test";
    private static final Set<String> SUPPORTED_TEST_VIDEO_EXTENSIONS = Set.of("mp4", "flv", "3gp");

    private final ConfigService configService;
    private final IRightHandConfigService rightHandConfigService;
    private final TencentAsrConfigManager configManager;
    private final OssTemplate ossTemplate;
    private final MediaUrlResolver mediaUrlResolver;
    private final TencentAsrSpeechRecognitionClient recognitionClient;

    @Override
    public Map<String, String> getMaskedConfig() {
        Map<String, String> config = configService.getConfigValues(TencentAsrConfigManager.CATEGORY);
        Map<String, String> result = CollectionUtil.isEmpty(config) ? new HashMap<>() : new HashMap<>(config);
        maskInPlace(result, "secretId");
        maskInPlace(result, "secretKey");
        return result;
    }

    @Override
    public void save(TencentAsrConfigUpdateCommand command) {
        validate(command);
        try {
            saveBoolean("enabled", command.getEnabled());
            saveSecret("secretId", command.getSecretId());
            saveSecret("secretKey", command.getSecretKey());
            saveString("region", command.getRegion());
            saveString("engineModelType", command.getEngineModelType());
            saveInteger("sentenceMaxLength", command.getSentenceMaxLength());
            saveInteger("speakerDiarization", command.getSpeakerDiarization());
            saveString("hotwordId", command.getHotwordId());
            saveString("hotwordList", command.getHotwordList());
            saveInteger("timeoutSeconds", command.getTimeoutSeconds());
            saveInteger("maxAttempts", command.getMaxAttempts());
            configManager.refresh();
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error(
                    Messages.get("log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.1"),
                    ex);
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.1"));
        }
    }

    @Override
    public TencentAsrTestResult test(TencentAsrTestRequest request) {
        MultipartFile file = validateTestFile(request);
        refreshAndValidateTestConfig();
        long start = System.currentTimeMillis();
        String uploadedPath = null;
        try {
            uploadedPath = ossTemplate.upload(file, TEST_UPLOAD_DIR);
            String fullUrl = mediaUrlResolver.toFullUrl(uploadedPath);
            String providerUrl = mediaUrlResolver.toProviderUrl(fullUrl);
            String lowerProviderUrl = StrUtil.blankToDefault(providerUrl, "").toLowerCase(Locale.ROOT);
            if (!lowerProviderUrl.startsWith("http://") && !lowerProviderUrl.startsWith("https://")) {
                log.error(Messages.get(
                        "log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.2",
                        uploadedPath));
                throw new ServiceException(Messages.get(
                        "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.2"));
            }

            SpeechRecognitionResult recognition = recognitionClient.recognizeForTest(providerUrl);
            return buildTestResult(file, recognition, System.currentTimeMillis() - start);
        } catch (ServiceException | OssException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.3",
                            file.getOriginalFilename()),
                    ex);
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.3"));
        } finally {
            deleteTestFile(uploadedPath);
        }
    }

    private void refreshAndValidateTestConfig() {
        configManager.refresh();
        TencentAsrProperties properties = configManager.getProperties();
        if (Objects.isNull(properties)
                || StrUtil.isBlank(properties.getSecretId())
                || StrUtil.isBlank(properties.getSecretKey())) {
            log.error(
                    Messages.get("log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.4"));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.4"));
        }
    }

    private MultipartFile validateTestFile(TencentAsrTestRequest request) {
        if (Objects.isNull(request)
                || Objects.isNull(request.getFile())
                || request.getFile().isEmpty()) {
            log.error(
                    Messages.get("log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.5"));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.5"));
        }
        MultipartFile file = request.getFile();
        String extension = StrUtil.blankToDefault(FilenameUtils.getExtension(file.getOriginalFilename()), "")
                .toLowerCase(Locale.ROOT);
        if (!SUPPORTED_TEST_VIDEO_EXTENSIONS.contains(extension)) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.6", extension));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.6"));
        }
        if (file.getSize() > MAX_TEST_FILE_SIZE) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.7",
                    file.getSize()));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.7"));
        }
        ossTemplate.validate(file);
        return file;
    }

    private TencentAsrTestResult buildTestResult(
            MultipartFile file, SpeechRecognitionResult recognition, long elapsedMs) {
        if (Objects.isNull(recognition)) {
            log.error(
                    Messages.get("log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.8"));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.8"));
        }
        List<TimedSubtitleCue> cues = CollectionUtil.isEmpty(recognition.getCues()) ? List.of() : recognition.getCues();
        TencentAsrTestResult result = new TencentAsrTestResult();
        result.setFileName(file.getOriginalFilename());
        result.setFileSize(file.getSize());
        result.setDurationSeconds(recognition.getDurationSeconds());
        result.setText(cues.stream()
                .map(TimedSubtitleCue::getText)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.joining("\n")));
        result.setRawText(recognition.getText());
        result.setCueCount(cues.size());
        result.setCues(cues);
        result.setElapsedMs(elapsedMs);
        return result;
    }

    private void deleteTestFile(String uploadedPath) {
        if (StrUtil.isBlank(uploadedPath)) {
            return;
        }
        try {
            if (!ossTemplate.deleteByUrl(uploadedPath)) {
                log.warn(Messages.get(
                        "log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.9",
                        uploadedPath));
            }
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.10",
                    uploadedPath,
                    ex.getMessage()));
        }
    }

    private void validate(TencentAsrConfigUpdateCommand command) {
        if (Objects.isNull(command)) {
            log.error(
                    Messages.get("log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.11"));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.9"));
        }
        validateRange(command.getSentenceMaxLength(), MIN_SENTENCE_LENGTH, MAX_SENTENCE_LENGTH, "字幕字数无效");
        validateRange(command.getSpeakerDiarization(), 0, 1, "说话人配置错");
        validateRange(command.getTimeoutSeconds(), MIN_TIMEOUT_SECONDS, MAX_TIMEOUT_SECONDS, "超时时间无效");
        validateRange(command.getMaxAttempts(), MIN_ATTEMPTS, MAX_ATTEMPTS, "重试次数无效");
        if (Boolean.TRUE.equals(command.getEnabled())) {
            Map<String, String> existing = configService.getConfigValues(TencentAsrConfigManager.CATEGORY);
            String secretId = effectiveSecret(command.getSecretId(), existing.get("secretId"));
            String secretKey = effectiveSecret(command.getSecretKey(), existing.get("secretKey"));
            if (StrUtil.isBlank(secretId)
                    || StrUtil.isBlank(secretKey)
                    || StrUtil.isBlank(command.getRegion())
                    || StrUtil.isBlank(command.getEngineModelType())) {
                log.error(Messages.get(
                        "log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.12"));
                throw new ServiceException(Messages.get(
                        "error.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.10"));
            }
        }
    }

    private void validateRange(Integer value, int min, int max, String errorMessage) {
        if (Objects.nonNull(value) && (value < min || value > max)) {
            log.error(Messages.get(
                    "log.application_core.compose.service.impl.tencent_asr_admin_config_service_impl.13",
                    value,
                    min,
                    max));
            throw new ServiceException(errorMessage);
        }
    }

    private String effectiveSecret(String submitted, String existing) {
        return StrUtil.isBlank(submitted) || submitted.contains(MASK_FLAG) ? existing : submitted.trim();
    }

    private void saveString(String name, String value) {
        if (Objects.nonNull(value)) {
            rightHandConfigService.upsertConfigValue(TencentAsrConfigManager.CATEGORY, name, value.trim());
        }
    }

    private void saveBoolean(String name, Boolean value) {
        if (Objects.nonNull(value)) {
            rightHandConfigService.upsertConfigValue(TencentAsrConfigManager.CATEGORY, name, String.valueOf(value));
        }
    }

    private void saveInteger(String name, Integer value) {
        if (Objects.nonNull(value)) {
            rightHandConfigService.upsertConfigValue(TencentAsrConfigManager.CATEGORY, name, String.valueOf(value));
        }
    }

    private void saveSecret(String name, String value) {
        if (StrUtil.isNotBlank(value) && !value.contains(MASK_FLAG)) {
            rightHandConfigService.upsertConfigValue(TencentAsrConfigManager.CATEGORY, name, value.trim());
        }
    }

    private void maskInPlace(Map<String, String> config, String key) {
        String value = config.get(key);
        if (StrUtil.isBlank(value)) {
            return;
        }
        config.put(
                key,
                value.length() > 8
                        ? value.substring(0, 4) + MASK_FLAG + value.substring(value.length() - 4)
                        : MASK_FLAG);
    }
}
