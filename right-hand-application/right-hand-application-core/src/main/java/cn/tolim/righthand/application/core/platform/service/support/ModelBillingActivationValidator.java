package cn.tolim.righthand.application.core.platform.service.support;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.support.exception.ServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ModelBillingActivationValidator {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ModelBillingActivationValidator() {}

    public static boolean isRequired(RightHandAiModel model) {
        if (model == null || StrUtil.isBlank(model.getCapabilityJson())) {
            return false;
        }
        try {
            return MAPPER.readTree(model.getCapabilityJson())
                    .path("requiresConfiguredBilling")
                    .asBoolean(false);
        } catch (Exception ex) {
            return false;
        }
    }

    public static void validateIfRequiredAndEnabled(RightHandAiModel model) {
        if (model != null && "0".equals(model.getStatus()) && isRequired(model)) {
            validate(model);
        }
    }

    public static void validateUpdate(RightHandAiModel previous, RightHandAiModel effective) {
        boolean protectedBefore = isRequired(previous);
        boolean protectedAfter = isRequired(effective);
        if (protectedBefore && !protectedAfter) {
            throw failure("billing protection removed, modelCode=" + previous.getModelCode(), "计费保护不可关闭");
        }
        if (effective != null && "0".equals(effective.getStatus()) && (protectedBefore || protectedAfter)) {
            validate(effective);
        }
    }

    public static void validate(RightHandAiModel model) {
        if (model == null) {
            throw failure("null model", "模型配置为空");
        }
        String mode =
                StrUtil.blankToDefault(model.getBillingMode(), "FIXED").trim().toUpperCase();
        if ("FIXED".equals(mode)) {
            if (model.getCostCredits() == null || model.getCostCredits().compareTo(BigDecimal.ZERO) < 0) {
                throw failure("fixed price missing, modelCode=" + model.getModelCode(), "模型价格未配置");
            }
            return;
        }
        if (!"SKU".equals(mode)) {
            throw failure("invalid billing mode=" + mode, "计费模式无效");
        }
        ModelBillingRuleValidator.validate(model);
    }

    private static ServiceException failure(String reason, String clientMessage) {
        log.warn("Model billing activation rejected: {}", reason);
        return new ServiceException(clientMessage);
    }
}
