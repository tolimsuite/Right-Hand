package cn.tolim.righthand.application.core.modelhealth.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.modelhealth.service.ModelHealthArchiveService;
import cn.tolim.righthand.application.core.platform.domain.RightHandModelHealthStat;
import cn.tolim.righthand.application.core.platform.service.IRightHandModelHealthStatService;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModelHealthArchiveServiceImpl implements ModelHealthArchiveService {

    private static final int BATCH_SIZE = 1000;
    private static final int MAX_LOOPS = 10000;
    private static final String HEADER =
            "bucket_time\tprovider_code\tmodel_code\tmedia_type\tsuccess_count\tfail_count\ttotal_latency_ms\tlast_error_message";

    @Value("${log.archive.path:./log-archive}")
    private String archiveRoot;

    private final IRightHandModelHealthStatService modelHealthStatService;

    @Override
    public int archiveAndCleanup(int keepDays) {
        int days = keepDays > 0 ? keepDays : 1;
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.DAY_OF_MONTH, -days);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        Date cutoff = calendar.getTime();

        Path dir = Paths.get(archiveRoot, "model-health");
        Path file = dir.resolve("model_health_" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()) + ".txt");
        int total = 0;
        SimpleDateFormat timeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        Writer writer = null;
        try {
            int loops = 0;
            while (loops++ < MAX_LOOPS) {
                List<RightHandModelHealthStat> batch =
                        modelHealthStatService.list(Wrappers.<RightHandModelHealthStat>lambdaQuery()
                                .lt(RightHandModelHealthStat::getBucketTime, cutoff)
                                .orderByAsc(RightHandModelHealthStat::getId)
                                .last("LIMIT " + BATCH_SIZE));
                if (CollectionUtil.isEmpty(batch)) {
                    break;
                }
                if (writer == null) {
                    Files.createDirectories(dir);
                    writer = new BufferedWriter(new OutputStreamWriter(
                            Files.newOutputStream(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND),
                            StandardCharsets.UTF_8));
                    writer.write(HEADER);
                    writer.write(System.lineSeparator());
                }
                List<Long> ids = new ArrayList<>(batch.size());
                for (RightHandModelHealthStat stat : batch) {
                    writer.write(toLine(stat, timeFormat));
                    writer.write(System.lineSeparator());
                    ids.add(stat.getId());
                }
                writer.flush();
                modelHealthStatService.removeByIds(ids);
                total += batch.size();
                if (batch.size() < BATCH_SIZE) {
                    break;
                }
            }
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.modelhealth.service.impl.model_health_archive_service_impl.1", total),
                    e);
        } finally {
            closeQuietly(writer);
        }
        if (total > 0) {
            log.info(Messages.get(
                    "log.application_core.modelhealth.service.impl.model_health_archive_service_impl.2",
                    days,
                    total,
                    file));
        }
        return total;
    }

    private String toLine(RightHandModelHealthStat stat, SimpleDateFormat timeFormat) {
        String error = StrUtil.nullToEmpty(stat.getLastErrorMessage())
                .replace('\t', ' ')
                .replace('\r', ' ')
                .replace('\n', ' ');
        return timeFormat.format(stat.getBucketTime()) + "\t"
                + StrUtil.nullToEmpty(stat.getProviderCode()) + "\t"
                + StrUtil.nullToEmpty(stat.getModelCode()) + "\t"
                + StrUtil.nullToEmpty(stat.getMediaType()) + "\t"
                + (stat.getSuccessCount() == null ? 0 : stat.getSuccessCount()) + "\t"
                + (stat.getFailCount() == null ? 0 : stat.getFailCount()) + "\t"
                + (stat.getTotalLatencyMs() == null ? 0 : stat.getTotalLatencyMs()) + "\t"
                + error;
    }

    private void closeQuietly(Writer writer) {
        if (writer != null) {
            try {
                writer.flush();
                writer.close();
            } catch (IOException e) {
                log.warn(Messages.get(
                        "log.application_core.modelhealth.service.impl.model_health_archive_service_impl.3",
                        e.getMessage()));
            }
        }
    }
}
