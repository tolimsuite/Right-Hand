package cn.tolim.righthand.mgt.config.test.tester;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.config.test.ConfigConnectivityTester;
import cn.tolim.righthand.communal.config.test.ConfigTestRequest;
import cn.tolim.righthand.communal.config.test.ConfigTestResult;
import cn.tolim.righthand.communal.moderation.ModerationRequest;
import cn.tolim.righthand.communal.moderation.ModerationResult;
import cn.tolim.righthand.communal.moderation.config.ImageModerationConfigManager;
import cn.tolim.righthand.communal.moderation.properties.ImageModerationProperties;
import cn.tolim.righthand.communal.moderation.tencent.TencentImageModerationClient;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ImageModerationTester implements ConfigConnectivityTester {

    private static final String MASK_FLAG = "****";

    private final TencentImageModerationClient tencentImageModerationClient;

    private final ImageModerationConfigManager imageModerationConfigManager;

    @Override
    public String testKey() {
        return "image-moderation";
    }

    @Override
    public ConfigTestResult test(ConfigTestRequest request) {
        Map<String, Object> payload = request.getPayload();
        String fileUrl = TesterPayloads.str(payload, "fileUrl");
        try {
            if (StrUtil.isBlank(fileUrl)) {
                ImageModerationProperties tmpProps = buildTmpProps(payload);
                if (StrUtil.hasBlank(tmpProps.getTencentSecretId(), tmpProps.getTencentSecretKey())) {
                    return ConfigTestResult.fail(
                            Messages.get("error.mgt.config.test.tester.image_moderation_tester.1"));
                }
                TencentImageModerationClient.ConnectivityProbeResult probe =
                        tencentImageModerationClient.probeConnectivity(tmpProps);
                ConfigTestResult result = probe.isOk()
                        ? ConfigTestResult.ok(probe.getMessage(), "tencent")
                        : ConfigTestResult.fail(probe.getMessage());
                result.setDetails(probe.getDetail());
                return result;
            }
            ModerationResult result = moderateForTest(payload, null, null, fileUrl);
            return buildResult(result);
        } catch (Exception e) {
            log.error(Messages.get("log.mgt.config.test.tester.image_moderation_tester.1", e.getMessage()), e);
            ConfigTestResult fail =
                    ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.image_moderation_tester.3"));
            fail.setDetails(e.getClass().getSimpleName() + ": " + StrUtil.trimToEmpty(e.getMessage()));
            return fail;
        }
    }

    public ModerationResult moderateForTest(
            Map<String, Object> payload, byte[] fileBytes, String fileName, String fileUrl) {
        ImageModerationProperties tmpProps = buildTmpProps(payload);
        if (StrUtil.hasBlank(tmpProps.getTencentSecretId(), tmpProps.getTencentSecretKey())) {
            log.error(Messages.get("log.mgt.config.test.tester.image_moderation_tester.2"));
            throw new IllegalArgumentException(Messages.get("error.mgt.config.test.tester.image_moderation_tester.1"));
        }

        ModerationRequest req = new ModerationRequest();
        req.setFileName(fileName);
        req.setBizSource("config_test");
        if (fileBytes != null && fileBytes.length > 0) {
            req.setFileContent(fileBytes);
        } else if (StrUtil.isNotBlank(fileUrl)) {
            req.setFileUrl(fileUrl);
        } else {
            log.error(Messages.get("log.mgt.config.test.tester.image_moderation_tester.3"));
            throw new IllegalArgumentException(Messages.get("error.mgt.config.test.tester.image_moderation_tester.2"));
        }

        return tencentImageModerationClient.moderateWith(tmpProps, req);
    }

    private ImageModerationProperties buildTmpProps(Map<String, Object> payload) {
        ImageModerationProperties props = new ImageModerationProperties();
        props.setEnabled(true);
        props.setProvider(TesterPayloads.str(payload, "provider", "tencent"));
        props.setTencentRegion(TesterPayloads.str(payload, "tencentRegion", "ap-shanghai"));
        props.setTencentSecretId(TesterPayloads.str(payload, "tencentSecretId"));
        props.setTencentSecretKey(resolveSecretKey(TesterPayloads.str(payload, "tencentSecretKey")));
        return props;
    }

    private String resolveSecretKey(String submitted) {
        if (StrUtil.isNotBlank(submitted) && !submitted.contains(MASK_FLAG)) {
            return submitted;
        }
        ImageModerationProperties saved = imageModerationConfigManager.getProperties();
        if (saved != null && StrUtil.isNotBlank(saved.getTencentSecretKey())) {
            return saved.getTencentSecretKey();
        }
        return submitted;
    }

    private ConfigTestResult buildResult(ModerationResult result) {
        if (result == null || result.isError()) {
            ConfigTestResult fail =
                    ConfigTestResult.fail(Messages.get("error.mgt.config.test.tester.image_moderation_tester.4"));
            fail.setDetails(result == null ? null : result.getErrorMessage());
            return fail;
        }
        String summary = StrUtil.format(
                "suggestion={}, label={}, score={}",
                StrUtil.trimToEmpty(result.getSuggestion()),
                StrUtil.trimToEmpty(result.getLabel()),
                result.getScore());
        ConfigTestResult ok = ConfigTestResult.ok(
                Messages.get(
                        "message.mgt.config.test.tester.image_moderation_tester.1",
                        StrUtil.trimToEmpty(result.getSuggestion())),
                "tencent");
        ok.setDetails(summary + "; raw=" + StrUtil.trimToEmpty(result.getRawJson()));
        return ok;
    }
}
