package cn.tolim.righthand.application.core.storyboard.listener;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.enums.MediaType;
import cn.tolim.righthand.application.core.media.event.MediaTaskCompletedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardImageGenerationService;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.annotation.Resource;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class StoryboardImageGenEventListener {
    private static final String BIZ_TASK_TYPE_IMAGE_GEN = "storyboard_image_generate";

    @Resource
    private RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @Resource
    private IStoryboardImageGenerationService storyboardImageGenerationService;

    @EventListener
    @Order(210)
    public void onMediaTaskCompleted(MediaTaskCompletedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getTaskId())) {
            return;
        }
        RightHandMediaTask mt = rightHandMediaTaskMapper.selectById(event.getTaskId());
        if (!isImageGenBizTask(mt)) {
            return;
        }
        if (MediaTaskStatus.FAILED.name().equals(mt.getStatus())) {
            storyboardImageGenerationService.onMediaImageTaskTerminal(mt.getId(), false, null);
            return;
        }
        if (MediaTaskStatus.SUCCEEDED.name().equals(mt.getStatus()) && StrUtil.isNotBlank(mt.getOssUrl())) {
            storyboardImageGenerationService.onMediaImageTaskTerminal(mt.getId(), true, mt.getOssUrl());
        }
    }

    @EventListener
    @Order(210)
    public void onMediaTaskOssPersisted(MediaTaskOssPersistedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getTaskId())) {
            return;
        }
        RightHandMediaTask mt = rightHandMediaTaskMapper.selectById(event.getTaskId());
        if (!isImageGenBizTask(mt)) {
            return;
        }
        if (StrUtil.isBlank(mt.getOssUrl())) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.listener.storyboard_image_gen_event_listener.1", mt.getId()));
            return;
        }
        storyboardImageGenerationService.onMediaImageTaskTerminal(mt.getId(), true, mt.getOssUrl());
    }

    private boolean isImageGenBizTask(RightHandMediaTask mt) {
        return Objects.nonNull(mt)
                && Objects.equals(MediaType.IMAGE.name(), mt.getMediaType())
                && BIZ_TASK_TYPE_IMAGE_GEN.equals(mt.getBizTaskType())
                && Objects.nonNull(mt.getBizTaskId());
    }
}
