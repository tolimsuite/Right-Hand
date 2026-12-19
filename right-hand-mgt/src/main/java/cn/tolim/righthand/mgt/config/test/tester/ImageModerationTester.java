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
                    return ConfigTestResult.fail("请填写完整密钥");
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
            log.error("图片审查连通性测试失败, error={}", e.getMessage(), e);
            ConfigTestResult fail = ConfigTestResult.fail("图片审查配置测试失败");
            fail.setDetails(e.getClass().getSimpleName() + ": " + StrUtil.trimToEmpty(e.getMessage()));
            return fail;
        }
    }

    public ModerationResult moderateForTest(
            Map<String, Object> payload, byte[] fileBytes, String fileName, String fileUrl) {
        ImageModerationProperties tmpProps = buildTmpProps(payload);
        if (StrUtil.hasBlank(tmpProps.getTencentSecretId(), tmpProps.getTencentSecretKey())) {
            log.error("图片审查测试缺少腾讯云密钥");
            throw new IllegalArgumentException("请填写完整密钥");
        }

        ModerationRequest req = new ModerationRequest();
        req.setFileName(fileName);
        req.setBizSource("config_test");
        if (fileBytes != null && fileBytes.length > 0) {
            req.setFileContent(fileBytes);
        } else if (StrUtil.isNotBlank(fileUrl)) {
            req.setFileUrl(fileUrl);
        } else {
            log.error("图片审查测试缺少图片来源");
            throw new IllegalArgumentException("请提供图片");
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
            ConfigTestResult fail = ConfigTestResult.fail("图片审查调用失败");
            fail.setDetails(result == null ? null : result.getErrorMessage());
            return fail;
        }
        String summary = StrUtil.format(
                "suggestion={}, label={}, score={}",
                StrUtil.trimToEmpty(result.getSuggestion()),
                StrUtil.trimToEmpty(result.getLabel()),
                result.getScore());
        ConfigTestResult ok = ConfigTestResult.ok("调用成功:" + StrUtil.trimToEmpty(result.getSuggestion()), "tencent");
        ok.setDetails(summary + "; raw=" + StrUtil.trimToEmpty(result.getRawJson()));
        return ok;
    }
}
