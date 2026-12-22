package cn.tolim.righthand.mgt.config.test;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.vo.ProviderModelVerificationItemVO;
import cn.tolim.righthand.application.core.platform.vo.ProviderModelVerificationVO;
import cn.tolim.righthand.communal.config.test.ConfigTestRequest;
import cn.tolim.righthand.communal.config.test.ConfigTestResult;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Verifies a provider's enabled text, image, video and audio models. Text models receive one minimal real request.
 * HEART media models are not generated in bulk here because each real generation consumes upstream quota and may
 * wait minutes; they remain pending until an operator runs the per-model Heart verification.
 */
@Service
@RequiredArgsConstructor
public class ProviderUpstreamVerificationService {
    private static final String KEY_PREFIX = "mgt.config.test.provider_upstream_verification_service.";
    private static final Set<String> VERIFIABLE_TYPES = Set.of("text", "image", "video", "audio");

    private final IRightHandAiProviderService providerService;
    private final IRightHandAiModelService modelService;
    private final AiModelConnectivityTester modelTester;

    public ProviderModelVerificationVO verify(Long providerId) {
        long started = System.nanoTime();
        RightHandAiProvider provider =
                providerId == null ? null : providerService.selectRightHandAiProviderById(providerId);
        if (provider == null) {
            throw new ServiceException(Messages.get("error." + KEY_PREFIX + "1"));
        }
        if (!"0".equals(provider.getStatus())) {
            throw new ServiceException(Messages.get("error." + KEY_PREFIX + "2"));
        }
        RightHandAiModel query = new RightHandAiModel();
        query.setProviderId(providerId);
        query.setStatus("0");
        List<RightHandAiModel> models = modelService.selectRightHandAiModelList(query).stream()
                .filter(model -> VERIFIABLE_TYPES.contains(model.getModelType()))
                .toList();
        if (models.isEmpty()) {
            throw new ServiceException(Messages.get("error." + KEY_PREFIX + "3"));
        }
        ProviderModelVerificationVO summary = new ProviderModelVerificationVO();
        summary.setProviderId(provider.getId());
        summary.setProviderName(provider.getProviderName());
        summary.setProviderCode(provider.getProviderCode());
        summary.setTotal(models.size());
        int verified = 0;
        int failed = 0;
        int pending = 0;
        for (RightHandAiModel model : models) {
            ProviderModelVerificationItemVO item = verifyOne(model);
            if (ProviderModelVerificationItemVO.STATE_VERIFIED.equals(item.getState())) {
                verified++;
            } else if (ProviderModelVerificationItemVO.STATE_CONFIRMATION_REQUIRED.equals(item.getState())) {
                pending++;
            } else {
                failed++;
            }
            summary.getModels().add(item);
        }
        summary.setVerified(verified);
        summary.setFailed(failed);
        summary.setConfirmationRequired(pending);
        summary.setElapsedMs((System.nanoTime() - started) / 1_000_000L);
        return summary;
    }

    private ProviderModelVerificationItemVO verifyOne(RightHandAiModel model) {
        long started = System.nanoTime();
        if (!"text".equalsIgnoreCase(model.getModelType())
                && (ModelInvocationModes.isHeart(model.getInvocationMode())
                        || StrUtil.isNotBlank(model.getHeartRouteKey()))) {
            ProviderModelVerificationItemVO item = itemFor(model, started);
            item.setState(ProviderModelVerificationItemVO.STATE_CONFIRMATION_REQUIRED);
            item.setMessage(Messages.get("message." + KEY_PREFIX + "1", model.getModelType()));
            return item;
        }
        ConfigTestResult outcome;
        try {
            ConfigTestRequest request = new ConfigTestRequest();
            request.setTestKey("ai-model");
            Map<String, Object> payload = new HashMap<>();
            payload.put("modelId", model.getId());
            request.setPayload(payload);
            outcome = modelTester.test(request);
        } catch (RuntimeException error) {
            outcome = ConfigTestResult.fail(
                    Messages.get("error." + KEY_PREFIX + "4", error.getClass().getSimpleName()));
        }
        ProviderModelVerificationItemVO item = itemFor(model, started);
        if (outcome == null) {
            item.setState(ProviderModelVerificationItemVO.STATE_FAILED);
            item.setMessage(Messages.get("error." + KEY_PREFIX + "4", "empty result"));
            return item;
        }
        item.setMessage(outcome.getMessage());
        item.setDetails(outcome.getDetails());
        item.setMediaStatus(outcome.getMediaStatus());
        if (outcome.isSuccess()) {
            item.setState(ProviderModelVerificationItemVO.STATE_VERIFIED);
        } else if ("confirmation".equals(outcome.getMediaStatus())) {
            item.setState(ProviderModelVerificationItemVO.STATE_CONFIRMATION_REQUIRED);
        } else {
            item.setState(ProviderModelVerificationItemVO.STATE_FAILED);
        }
        return item;
    }

    private static ProviderModelVerificationItemVO itemFor(RightHandAiModel model, long started) {
        ProviderModelVerificationItemVO item = new ProviderModelVerificationItemVO();
        item.setModelId(model.getId());
        item.setModelCode(model.getModelCode());
        item.setModelName(model.getModelName());
        item.setModelType(model.getModelType());
        item.setElapsedMs((System.nanoTime() - started) / 1_000_000L);
        return item;
    }
}
