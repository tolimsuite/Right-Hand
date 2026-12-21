package cn.tolim.righthand.application.core.media.provider.audio;

import cn.tolim.righthand.application.core.media.provider.AudioOutputItem;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaResultMapper;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import java.util.List;

public final class AudioResultManifestSupport {
    private AudioResultManifestSupport() {}

    public static void persist(
            RightHandMediaTask task, List<AudioOutputItem> outputs, RightHandMediaResultMapper mapper) {
        if (outputs == null || outputs.isEmpty()) return;
        String operator = task.getUserId() == null ? "" : task.getUserId().toString();
        int index = 0;
        for (AudioOutputItem item : outputs) {
            if (item == null || item.getUrl() == null || item.getUrl().isBlank())
                throw new cn.tolim.righthand.support.exception.ServiceException(
                        Messages.get("error.application_core.media.provider.audio.audio_result_manifest_support.1"));
            mapper.upsertTaskResult(task.getId(), index, item.getMediaType(), item.getUrl(), operator);
            LambdaUpdateWrapper<RightHandMediaResult> update = new LambdaUpdateWrapper<>();
            update.eq(RightHandMediaResult::getTaskId, task.getId()).eq(RightHandMediaResult::getResultIndex, index);
            update.set(
                    RightHandMediaResult::getMetadataJson,
                    MediaTaskPayloadSanitizer.sanitizeForStorage(JSON.toJSONString(item)));
            if (Boolean.TRUE.equals(item.getPersisted())) update.set(RightHandMediaResult::getOssUrl, item.getUrl());
            mapper.update(null, update);
            index++;
        }
    }
}
