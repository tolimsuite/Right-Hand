package cn.tolim.righthand.application.core.storyboard.listener;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.enums.MediaType;
import cn.tolim.righthand.application.core.media.event.MediaTaskCompletedEvent;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardVideoGenerationService;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.annotation.Resource;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class StoryboardVideoGenEventListener {
    private static final String BIZ_TASK_TYPE_VIDEO_GEN = "storyboard_video_generate";

    @Resource
    private RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @Resource
    private IStoryboardVideoGenerationService storyboardVideoGenerationService;

    @EventListener
    @Order(210)
    public void onMediaTaskCompleted(MediaTaskCompletedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getTaskId())) {
            return;
        }
        RightHandMediaTask mt = rightHandMediaTaskMapper.selectById(event.getTaskId());
        if (!isVideoGenBizTask(mt)) {
            return;
        }
        if (MediaTaskStatus.FAILED.name().equals(mt.getStatus())) {
            storyboardVideoGenerationService.onMediaVideoTaskTerminal(mt.getId(), false, null);
            return;
        }
        if (MediaTaskStatus.SUCCEEDED.name().equals(mt.getStatus()) && StrUtil.isNotBlank(mt.getOssUrl())) {
            storyboardVideoGenerationService.onMediaVideoTaskTerminal(mt.getId(), true, mt.getOssUrl());
        }
    }

    @EventListener
    @Order(210)
    public void onMediaTaskOssPersisted(MediaTaskOssPersistedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getTaskId())) {
            return;
        }
        RightHandMediaTask mt = rightHandMediaTaskMapper.selectById(event.getTaskId());
        if (!isVideoGenBizTask(mt)) {
            return;
        }
        if (StrUtil.isBlank(mt.getOssUrl())) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.listener.storyboard_video_gen_event_listener.1", mt.getId()));
            return;
        }
        storyboardVideoGenerationService.onMediaVideoTaskTerminal(mt.getId(), true, mt.getOssUrl());
    }

    private boolean isVideoGenBizTask(RightHandMediaTask mt) {
        return Objects.nonNull(mt)
                && Objects.equals(MediaType.VIDEO.name(), mt.getMediaType())
                && BIZ_TASK_TYPE_VIDEO_GEN.equals(mt.getBizTaskType())
                && Objects.nonNull(mt.getBizTaskId());
    }
}
