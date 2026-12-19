package cn.tolim.righthand.application.core.media.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.MinimaxH3Constants;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.MinimaxH3CallbackSupport;
import cn.tolim.righthand.application.core.media.provider.ProviderResponseHelper;
import cn.tolim.righthand.application.core.media.service.MinimaxH3CallbackService;
import cn.tolim.righthand.application.core.media.service.TaskDispatchService;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandMediaTaskService;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MinimaxH3CallbackServiceImpl implements MinimaxH3CallbackService {

    private final IRightHandMediaTaskService rightHandMediaTaskService;
    private final IAiModelConfigService aiModelConfigService;
    private final TaskDispatchService taskDispatchService;

    @Override
    public String handleCallback(String rawBody) {
        try {
            JsonNode root = ProviderResponseHelper.readTree(rawBody);
            String challenge = text(root, "challenge");
            if (StrUtil.isNotBlank(challenge)) {
                return challenge;
            }
            String providerTaskId = text(root == null ? null : root.path("task"), "id");
            if (StrUtil.isBlank(providerTaskId)) {
                providerTaskId = text(root, "task_id");
            }
            if (StrUtil.isBlank(providerTaskId)) {
                log.warn("MiniMax H3 callback missing task id");
                return null;
            }
            RightHandMediaTask task = findActiveTask(providerTaskId);
            if (task == null) {
                log.info("MiniMax H3 callback did not match an active task");
                return null;
            }
            AiModelConfigVo config = resolveModel(task);
            if (!isExpectedConfig(config)
                    || StrUtil.isBlank(MinimaxH3CallbackSupport.resolveCallbackUrlForSubmission(config))) {
                log.warn("MiniMax H3 callback model configuration unavailable, taskId={}", task.getId());
                return null;
            }
            taskDispatchService.scheduleImmediatePollIfWaitingCallback(task);
        } catch (Exception ex) {
            log.error("MiniMax H3 callback processing failed; polling remains authoritative", ex);
        }
        return null;
    }

    private RightHandMediaTask findActiveTask(String providerTaskId) {
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(
                        RightHandMediaTask::getId,
                        RightHandMediaTask::getModelName,
                        RightHandMediaTask::getProtocol,
                        RightHandMediaTask::getProviderTaskId,
                        RightHandMediaTask::getStatus,
                        RightHandMediaTask::getUserId)
                .eq(RightHandMediaTask::getProviderTaskId, providerTaskId)
                .eq(RightHandMediaTask::getProtocol, MinimaxH3Constants.PROTOCOL_VIDEO)
                .eq(RightHandMediaTask::getStatus, MediaTaskStatus.WAIT_CALLBACK.name())
                .orderByDesc(RightHandMediaTask::getId)
                .last("LIMIT 1");
        return rightHandMediaTaskService.getOne(wrapper, false);
    }

    private AiModelConfigVo resolveModel(RightHandMediaTask task) {
        try {
            return aiModelConfigService.selectByModelCodeForUser(task.getModelName(), task.getUserId());
        } catch (Exception ex) {
            log.warn(
                    "MiniMax H3 callback cannot resolve model, taskId={}, error={}",
                    task.getId(),
                    ex.getClass().getSimpleName());
            return null;
        }
    }

    private boolean isExpectedConfig(AiModelConfigVo config) {
        return config != null
                && (MinimaxH3Constants.PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(config.getProviderCode()))
                        || MinimaxH3Constants.LEGACY_PROVIDER_CODE.equalsIgnoreCase(
                                StrUtil.trim(config.getProviderCode())))
                && MinimaxH3Constants.PROTOCOL_VIDEO.equalsIgnoreCase(StrUtil.trim(config.getProtocol()))
                && MinimaxH3Constants.MODEL_CODES.contains(config.getModelCode());
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.isObject()) {
            return null;
        }
        return StrUtil.trimToNull(node.path(field).asText(null));
    }
}
