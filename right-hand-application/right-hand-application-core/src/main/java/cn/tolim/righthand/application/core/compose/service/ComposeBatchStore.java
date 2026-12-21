package cn.tolim.righthand.application.core.compose.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.domain.ComposePendingContext;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ComposeBatchStore {

    private static final String CTX_PREFIX = "compose:ctx:";

    private static final String TRIGGERED_PREFIX = "compose:triggered:";

    private static final String FAILED_PREFIX = "compose:failed:";

    private static final String VOICEOVER_SLOT_PREFIX = "compose:batch:slot:";

    private static final String EXPORT_SLOT_PREFIX = "compose:export:slot:";

    private static final String EXPORT_LOCK_PREFIX = "compose:export:lock:";

    private static final long CTX_TTL_HOURS = 24L;

    private static final long EXPORT_LOCK_TTL_SECONDS = 180L;

    private final StringRedisTemplate stringRedisTemplate;

    private static final org.springframework.data.redis.core.script.DefaultRedisScript<Long> DELETE_SLOT_SCRIPT =
            new org.springframework.data.redis.core.script.DefaultRedisScript<>(
                    "if redis.call('get', KEYS[1]) == ARGV[1] then "
                            + "return redis.call('del', KEYS[1]) else return 0 end",
                    Long.class);

    public void saveContext(ComposePendingContext context) {
        if (context == null || StrUtil.isBlank(context.getComposeBatchId())) {
            return;
        }
        stringRedisTemplate
                .opsForValue()
                .set(
                        CTX_PREFIX + context.getComposeBatchId(),
                        JSON.toJSONString(context),
                        CTX_TTL_HOURS,
                        TimeUnit.HOURS);
    }

    public ComposePendingContext getContext(String batchId) {
        if (StrUtil.isBlank(batchId)) {
            return null;
        }
        String raw = stringRedisTemplate.opsForValue().get(CTX_PREFIX + batchId);
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        try {
            return JSON.parseObject(raw, ComposePendingContext.class);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.compose.service.compose_batch_store.1", batchId), e);
            return null;
        }
    }

    public boolean markTriggered(String batchId) {
        Boolean ok = stringRedisTemplate
                .opsForValue()
                .setIfAbsent(TRIGGERED_PREFIX + batchId, "1", CTX_TTL_HOURS, TimeUnit.HOURS);
        return Boolean.TRUE.equals(ok);
    }

    public void markFailed(String batchId) {
        stringRedisTemplate.opsForValue().set(FAILED_PREFIX + batchId, "1", CTX_TTL_HOURS, TimeUnit.HOURS);
    }

    public boolean isFailed(String batchId) {
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(FAILED_PREFIX + batchId));
    }

    public void clearContext(String batchId) {
        try {
            stringRedisTemplate.delete(CTX_PREFIX + batchId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.compose.service.compose_batch_store.2", batchId), e);
        }
    }

    public void saveVoiceoverSlot(String batchId, BatchTaskSlotReservation reservation) {
        saveSlot(VOICEOVER_SLOT_PREFIX + batchId, reservation);
    }

    public BatchTaskSlotReservation getVoiceoverSlot(String batchId) {
        return getSlot(VOICEOVER_SLOT_PREFIX + batchId);
    }

    public void clearVoiceoverSlot(String batchId, BatchTaskSlotReservation reservation) {
        clearSlot(VOICEOVER_SLOT_PREFIX + batchId, reservation);
    }

    public void saveExportSlot(Long episodeEditorId, BatchTaskSlotReservation reservation) {
        saveSlot(EXPORT_SLOT_PREFIX + episodeEditorId, reservation);
    }

    public BatchTaskSlotReservation getExportSlot(Long episodeEditorId) {
        return getSlot(EXPORT_SLOT_PREFIX + episodeEditorId);
    }

    public void clearExportSlot(Long episodeEditorId, BatchTaskSlotReservation reservation) {
        clearSlot(EXPORT_SLOT_PREFIX + episodeEditorId, reservation);
    }

    private void saveSlot(String key, BatchTaskSlotReservation reservation) {
        if (StrUtil.isBlank(key) || reservation == null || StrUtil.isBlank(reservation.ownerToken())) {
            throw new IllegalArgumentException("slot reservation is required");
        }
        stringRedisTemplate.opsForValue().set(key, JSON.toJSONString(reservation));
    }

    private BatchTaskSlotReservation getSlot(String key) {
        String raw = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        try {
            return JSON.parseObject(raw, BatchTaskSlotReservation.class);
        } catch (Exception ex) {
            log.error(Messages.get("log.application_core.compose.service.compose_batch_store.3", key), ex);
            throw ex;
        }
    }

    private void clearSlot(String key, BatchTaskSlotReservation reservation) {
        if (reservation == null) {
            return;
        }
        try {
            stringRedisTemplate.execute(DELETE_SLOT_SCRIPT, java.util.List.of(key), JSON.toJSONString(reservation));
        } catch (Exception ex) {
            log.warn(Messages.get("log.application_core.compose.service.compose_batch_store.4", key), ex);
        }
    }

    public boolean tryExportLock(Long episodeEditorId) {
        Boolean ok = stringRedisTemplate
                .opsForValue()
                .setIfAbsent(EXPORT_LOCK_PREFIX + episodeEditorId, "1", EXPORT_LOCK_TTL_SECONDS, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(ok);
    }

    public void unlockExport(Long episodeEditorId) {
        try {
            stringRedisTemplate.delete(EXPORT_LOCK_PREFIX + episodeEditorId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.compose.service.compose_batch_store.5", episodeEditorId), e);
        }
    }
}
