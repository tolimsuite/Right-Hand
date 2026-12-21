package cn.tolim.righthand.application.core.media.provider.audio;

import cn.tolim.righthand.application.core.media.dto.OfficialAudioTaskView;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OfficialAudioTaskAccess {
    private final RightHandMediaTaskMapper tasks;
    private final IMediaGenerationService generation;

    public OfficialAudioTaskView replay(
            cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest request) {
        if (request == null || request.getOfficialIdempotencyKey() == null) return null;
        var task = tasks
                .selectList(com.baomidou.mybatisplus.core.toolkit.Wrappers
                        .<cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask>lambdaQuery()
                        .eq(
                                cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask
                                        ::getIdempotencyKey,
                                request.getOfficialIdempotencyKey())
                        .eq(
                                cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask::getUserId,
                                request.getUserId())
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (task == null) return null;
        String digest = null;
        try {
            digest = com.alibaba
                    .fastjson2
                    .JSON
                    .parseObject(task.getRequestJson())
                    .getString("officialInputDigest");
        } catch (RuntimeException ignored) {
        }
        if (!"AUDIO".equals(task.getMediaType())
                || request.getOfficialInputDigest() == null
                || !request.getOfficialInputDigest().equals(digest))
            throw cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID
                    .reject(Messages.get("error.application_core.media.provider.audio.official_audio_task_access.2"));
        return OfficialAudioTaskView.from(generation.queryTaskLocal(task.getId()));
    }

    public OfficialAudioTaskView query(Long taskId, Long userId) {
        if (taskId == null || taskId <= 0 || userId == null || userId == 0)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        var task = tasks.selectById(taskId);
        if (task == null || !java.util.Objects.equals(userId, task.getUserId()) || !"AUDIO".equals(task.getMediaType()))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.audio.official_audio_task_access.1"));
        return OfficialAudioTaskView.from(generation.queryTaskLocal(taskId));
    }
}
