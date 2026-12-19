package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.platform.service.IRightHandImageModerationLogService;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component("moderationLogTask")
public class ModerationLogTask {

    @Autowired
    private IRightHandImageModerationLogService rightHandImageModerationLogService;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public void cleanExpired() {
        if (!running.compareAndSet(false, true)) {
            log.debug("图片审查日志清理上一轮仍在执行，跳过本次触发");
            return;
        }
        try {
            int count = rightHandImageModerationLogService.cleanExpired();
            if (count > 0) {
                log.info("清理过期图片审查日志完成, 删除数量={}", count);
            }
        } catch (Exception e) {
            log.error("清理过期图片审查日志异常", e);
        } finally {
            running.set(false);
        }
    }
}
