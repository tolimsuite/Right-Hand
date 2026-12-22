package cn.tolim.righthand.consumer.media.yyz;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.dto.CallbackRequest;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.service.TaskDispatchService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.security.MessageDigest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.codec.Utf8;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/callback/media")
@RequiredArgsConstructor
public class CallbackController {

    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;
    private final TaskDispatchService taskDispatchService;
    private final IRightHandAiModelService rightHandAiModelService;
    private final IRightHandAiProviderService rightHandAiProviderService;

    @Value("${media.callback.generic-enabled:false}")
    private boolean genericCallbackEnabled;

    @Value("${media.callback.generic-token:}")
    private String genericCallbackToken;

    @Anonymous
    @PostMapping("/{providerCode}")
    public AjaxResult onCallback(
            @PathVariable String providerCode,
            @RequestParam(required = false) String token,
            @RequestBody CallbackRequest request) {
        log.info(Messages.get(
                "log.consumer.media.yyz.callback_controller.1",
                providerCode,
                request.getProviderTaskId(),
                request.getStatus()));

        if (!genericCallbackEnabled) {
            log.warn(Messages.get("log.consumer.media.yyz.callback_controller.2", providerCode));
            return AjaxResult.success();
        }
        if (StrUtil.isBlank(genericCallbackToken) || !constantTimeEquals(genericCallbackToken, token)) {
            log.warn(Messages.get(
                    "log.consumer.media.yyz.callback_controller.3", providerCode, request.getProviderTaskId()));
            return AjaxResult.success();
        }

        if (StrUtil.isBlank(request.getProviderTaskId())) {
            log.warn(Messages.get("log.consumer.media.yyz.callback_controller.4", providerCode));
            return AjaxResult.success();
        }

        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RightHandMediaTask::getProviderTaskId, request.getProviderTaskId());
        wrapper.in(
                RightHandMediaTask::getStatus,
                MediaTaskStatus.WAIT_CALLBACK.name(),
                MediaTaskStatus.WAIT_POLL.name(),
                MediaTaskStatus.PROCESSING.name());
        wrapper.last("LIMIT 1");

        RightHandMediaTask task = rightHandMediaTaskMapper.selectList(wrapper).stream()
                .findFirst()
                .orElse(null);
        if (task == null) {
            log.info(Messages.get("log.consumer.media.yyz.callback_controller.5", request.getProviderTaskId()));
            return AjaxResult.success();
        }

        String actualProviderCode = resolveProviderCodeByModelName(task.getModelName());
        if (!StrUtil.equals(providerCode, actualProviderCode)) {
            log.warn(Messages.get(
                    "log.consumer.media.yyz.callback_controller.6",
                    providerCode,
                    actualProviderCode,
                    task.getId(),
                    request.getProviderTaskId()));
            return AjaxResult.success();
        }

        taskDispatchService.scheduleImmediatePoll(task);

        return AjaxResult.success();
    }

    private boolean constantTimeEquals(String expected, String actual) {
        if (StrUtil.isBlank(actual)) {
            return false;
        }
        return MessageDigest.isEqual(Utf8.encode(expected), Utf8.encode(actual));
    }

    private String resolveProviderCodeByModelName(String modelName) {
        if (StrUtil.isBlank(modelName)) {
            return null;
        }
        try {
            RightHandAiModel model = rightHandAiModelService
                    .list(new LambdaQueryWrapper<RightHandAiModel>()
                            .eq(RightHandAiModel::getModelCode, modelName)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (model == null || model.getProviderId() == null) {
                return null;
            }
            RightHandAiProvider provider = rightHandAiProviderService.getById(model.getProviderId());
            return provider != null ? provider.getProviderCode() : null;
        } catch (Exception ex) {
            log.warn(Messages.get("log.consumer.media.yyz.callback_controller.7", modelName), ex);
            return null;
        }
    }
}
