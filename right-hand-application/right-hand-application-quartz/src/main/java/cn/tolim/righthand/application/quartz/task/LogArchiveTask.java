package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.system.service.ILogArchiveService;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component("logArchiveTask")
public class LogArchiveTask {

    private static final int DEFAULT_KEEP_DAYS = 10;

    @Autowired
    private ILogArchiveService logArchiveService;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public void archive() {
        archive(DEFAULT_KEEP_DAYS);
    }

    public void archive(Integer keepDays) {
        if (!running.compareAndSet(false, true)) {
            log.debug(Messages.get("log.application_quartz.task.log_archive_task.1"));
            return;
        }
        try {
            int days = keepDays != null && keepDays > 0 ? keepDays : DEFAULT_KEEP_DAYS;
            int oper = logArchiveService.archiveOperLog(days);
            int login = logArchiveService.archiveLogininfor(days);
            if (oper > 0 || login > 0) {
                log.info(Messages.get("log.application_quartz.task.log_archive_task.2", days, oper, login));
            }
        } finally {
            running.set(false);
        }
    }

    public void archiveOper(Integer keepDays) {
        int days = keepDays != null && keepDays > 0 ? keepDays : DEFAULT_KEEP_DAYS;
        logArchiveService.archiveOperLog(days);
    }

    public void archiveLogin(Integer keepDays) {
        int days = keepDays != null && keepDays > 0 ? keepDays : DEFAULT_KEEP_DAYS;
        logArchiveService.archiveLogininfor(days);
    }
}
