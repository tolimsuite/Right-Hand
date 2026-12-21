package cn.tolim.righthand.application.core.agent;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AgentDefaultParamsApplier {
    public static final String PARAM_SIZE = "size";
    public static final String PARAM_ASPECT_RATIO = "aspectRatio";
    public static final String PARAM_OUTPUT_COUNT = "outputCount";
    public static final String PARAM_DURATION_SECONDS = "durationSeconds";

    private static final String OPTIONS_ASPECT_RATIO = "aspect_ratio";
    private static final String OPTIONS_DURATION = "duration";

    public void applyToImage(
            AgentModelDefault defaults, MediaImageGenerateRequest request, AiModelConfigVo modelConfig) {
        if (defaults == null
                || !defaults.hasDefaultParams()
                || Objects.isNull(request)
                || Objects.isNull(modelConfig)) {
            return;
        }
        Map<String, Object> params = defaults.getDefaultParams();

        if (Boolean.TRUE.equals(modelConfig.getSupportsSizePreset())
                && StrUtil.isBlank(request.getSize())
                && params.get(PARAM_SIZE) instanceof String size
                && StrUtil.isNotBlank(size)) {
            request.setSize(size);
            log.info(Messages.get(
                    "log.application_core.agent.agent_default_params_applier.1", size, modelConfig.getModelCode()));
        }

        if (Boolean.TRUE.equals(modelConfig.getSupportsAspectRatio())
                && params.get(PARAM_ASPECT_RATIO) instanceof String aspectRatio
                && StrUtil.isNotBlank(aspectRatio)) {
            Map<String, Object> options = ensureOptions(request);
            Object existing = options.putIfAbsent(OPTIONS_ASPECT_RATIO, aspectRatio);
            if (existing == null) {
                log.info(Messages.get(
                        "log.application_core.agent.agent_default_params_applier.2",
                        aspectRatio,
                        modelConfig.getModelCode()));
            }
        }

        if (params.get(PARAM_OUTPUT_COUNT) instanceof Number outputCount) {
            int target = outputCount.intValue();
            Integer maxOutput = modelConfig.getMaxOutputCount();
            if (maxOutput != null && maxOutput > 0) {
                target = Math.min(target, maxOutput);
            }
            if (target > 0 && (request.getExpectedImageCount() == null || request.getExpectedImageCount() <= 0)) {
                request.setExpectedImageCount(target);
                log.info(Messages.get(
                        "log.application_core.agent.agent_default_params_applier.3",
                        target,
                        modelConfig.getModelCode()));
            }
        }
    }

    public void applyToVideo(
            AgentModelDefault defaults, MediaVideoGenerateRequest request, AiModelConfigVo modelConfig) {
        if (defaults == null
                || !defaults.hasDefaultParams()
                || Objects.isNull(request)
                || Objects.isNull(modelConfig)) {
            return;
        }
        Map<String, Object> params = defaults.getDefaultParams();

        if (Boolean.TRUE.equals(modelConfig.getSupportsSizePreset())
                && params.get(PARAM_SIZE) instanceof String size
                && StrUtil.isNotBlank(size)) {
            Map<String, Object> options = ensureVideoOptions(request);
            Object existing = options.putIfAbsent(PARAM_SIZE, size);
            if (existing == null) {
                log.info(Messages.get(
                        "log.application_core.agent.agent_default_params_applier.4", size, modelConfig.getModelCode()));
            }
        }

        if (Boolean.TRUE.equals(modelConfig.getSupportsAspectRatio())
                && StrUtil.isBlank(request.getAspectRatio())
                && params.get(PARAM_ASPECT_RATIO) instanceof String aspectRatio
                && StrUtil.isNotBlank(aspectRatio)) {
            request.setAspectRatio(aspectRatio);
            log.info(Messages.get(
                    "log.application_core.agent.agent_default_params_applier.5",
                    aspectRatio,
                    modelConfig.getModelCode()));
        }

        if (Boolean.TRUE.equals(modelConfig.getSupportsDuration())
                && request.getDurationSeconds() == null
                && params.get(PARAM_DURATION_SECONDS) instanceof Number duration) {
            int intValue = duration.intValue();
            if (intValue > 0) {
                request.setDurationSeconds(intValue);
                log.info(Messages.get(
                        "log.application_core.agent.agent_default_params_applier.6",
                        intValue,
                        modelConfig.getModelCode()));
            }
        }
    }

    private Map<String, Object> ensureOptions(MediaImageGenerateRequest request) {
        Map<String, Object> options = request.getOptions();
        if (options == null) {
            options = new LinkedHashMap<>();
            request.setOptions(options);
        }
        return options;
    }

    private Map<String, Object> ensureVideoOptions(MediaVideoGenerateRequest request) {
        Map<String, Object> options = request.getOptions();
        if (options == null) {
            options = new LinkedHashMap<>();
            request.setOptions(options);
        }
        return options;
    }
}
