package cn.tolim.righthand.application.core.system.service.impl;

import cn.tolim.righthand.application.core.system.mapper.SysLogininforMapper;
import cn.tolim.righthand.application.core.system.mapper.SysOperLogMapper;
import cn.tolim.righthand.application.core.system.service.ILogArchiveService;
import cn.tolim.righthand.core.domain.SysLogininfor;
import cn.tolim.righthand.core.domain.SysOperLog;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class LogArchiveServiceImpl implements ILogArchiveService {

    private static final Logger log = LoggerFactory.getLogger(LogArchiveServiceImpl.class);

    private static final int BATCH_SIZE = 1000;
    private static final long MAX_FILE_BYTES = 2L * 1024 * 1024;
    private static final int MAX_LOOPS = 100000;

    @Value("${log.archive.path:./log-archive}")
    private String archiveRoot;

    @Autowired
    private SysOperLogMapper operLogMapper;

    @Autowired
    private SysLogininforMapper logininforMapper;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public int archiveOperLog(int keepDays) {
        Date cutoff = cutoffOf(keepDays);
        Path dir = Paths.get(archiveRoot, "oper");
        String prefix = "oper-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        int total = 0;
        try (RotatingWriter writer = new RotatingWriter(dir, prefix)) {
            int loops = 0;
            while (loops++ < MAX_LOOPS) {
                List<SysOperLog> batch = operLogMapper.selectOperLogBeforeTime(cutoff, BATCH_SIZE);
                if (batch == null || batch.isEmpty()) {
                    break;
                }
                Long[] ids = new Long[batch.size()];
                for (int i = 0; i < batch.size(); i++) {
                    SysOperLog item = batch.get(i);
                    writer.writeLine(toJson(item));
                    ids[i] = item.getOperId();
                }
                writer.flush();
                operLogMapper.deleteOperLogByIds(ids);
                total += batch.size();
                if (batch.size() < BATCH_SIZE) {
                    break;
                }
            }
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.system.service.impl.log_archive_service_impl.1", total), e);
        }
        if (total > 0) {
            log.info(Messages.get("log.application_core.system.service.impl.log_archive_service_impl.2", total, dir));
        }
        return total;
    }

    @Override
    public int archiveLogininfor(int keepDays) {
        Date cutoff = cutoffOf(keepDays);
        Path dir = Paths.get(archiveRoot, "login");
        String prefix = "login-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        int total = 0;
        try (RotatingWriter writer = new RotatingWriter(dir, prefix)) {
            int loops = 0;
            while (loops++ < MAX_LOOPS) {
                List<SysLogininfor> batch = logininforMapper.selectLogininforBeforeTime(cutoff, BATCH_SIZE);
                if (batch == null || batch.isEmpty()) {
                    break;
                }
                Long[] ids = new Long[batch.size()];
                for (int i = 0; i < batch.size(); i++) {
                    SysLogininfor item = batch.get(i);
                    writer.writeLine(toJson(item));
                    ids[i] = item.getInfoId();
                }
                writer.flush();
                logininforMapper.deleteLogininforByIds(ids);
                total += batch.size();
                if (batch.size() < BATCH_SIZE) {
                    break;
                }
            }
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.system.service.impl.log_archive_service_impl.3", total), e);
        }
        if (total > 0) {
            log.info(Messages.get("log.application_core.system.service.impl.log_archive_service_impl.4", total, dir));
        }
        return total;
    }

    private Date cutoffOf(int keepDays) {
        int days = keepDays > 0 ? keepDays : 1;
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, -days);
        return c.getTime();
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return String.valueOf(obj);
        }
    }

    private static final class RotatingWriter implements AutoCloseable {
        private final Path dir;
        private final String prefix;
        private int partIndex = 0;
        private long currentBytes = 0;
        private Writer writer;

        RotatingWriter(Path dir, String prefix) throws IOException {
            this.dir = dir;
            this.prefix = prefix;
            Files.createDirectories(dir);
            openNext();
        }

        private void openNext() throws IOException {
            close();
            partIndex++;
            currentBytes = 0;
            Path file = dir.resolve(prefix + "-" + partIndex + ".log");
            writer = new BufferedWriter(new OutputStreamWriter(Files.newOutputStream(file), StandardCharsets.UTF_8));
        }

        void writeLine(String line) throws IOException {
            byte[] bytes = (line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8);
            if (currentBytes > 0 && currentBytes + bytes.length > MAX_FILE_BYTES) {
                openNext();
            }
            writer.write(line);
            writer.write(System.lineSeparator());
            currentBytes += bytes.length;
        }

        void flush() throws IOException {
            if (writer != null) {
                writer.flush();
            }
        }

        @Override
        public void close() {
            if (writer != null) {
                try {
                    writer.flush();
                    writer.close();
                } catch (IOException ignored) {
                } finally {
                    writer = null;
                }
            }
        }
    }
}
