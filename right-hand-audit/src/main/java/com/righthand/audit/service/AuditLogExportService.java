package com.righthand.audit.service;

import com.righthand.audit.infrastructure.persistence.AuditLogEntity;
import com.righthand.audit.infrastructure.persistence.AuditLogExportRepository;
import java.io.IOException;
import java.io.Writer;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class AuditLogExportService {
    private static final int BATCH_SIZE = 500;
    private static final String CSV_HEADER =
            "id,traceId,actorUserId,httpMethod,path,statusCode,outcome,durationMs,occurredAt";

    private final AuditLogExportRepository auditLogExportRepository;
    private final ObjectMapper objectMapper;

    public AuditLogExportService(
            AuditLogExportRepository auditLogExportRepository, ObjectMapper objectMapper) {
        this.auditLogExportRepository = auditLogExportRepository;
        this.objectMapper = objectMapper;
    }

    public void export(AuditExportQuery query, Writer writer) throws IOException {
        if (query.format() == AuditExportFormat.CSV) {
            writer.write(CSV_HEADER);
            writer.write('\n');
        }
        Instant cursorOccurredAt = null;
        Long cursorId = null;
        int remaining = query.limit();
        while (remaining > 0) {
            int batchSize = Math.min(BATCH_SIZE, remaining);
            List<AuditLogEntity> batch = auditLogExportRepository.findBatch(
                    query.filter(), cursorOccurredAt, cursorId, batchSize);
            if (batch.isEmpty()) {
                return;
            }
            for (AuditLogEntity entity : batch) {
                writer.write(serialize(query.format(), entity));
                writer.write('\n');
            }
            writer.flush();
            remaining -= batch.size();
            AuditLogEntity last = batch.getLast();
            cursorOccurredAt = last.getOccurredAt();
            cursorId = last.getId();
            if (batch.size() < batchSize) {
                return;
            }
        }
    }

    private String serialize(AuditExportFormat format, AuditLogEntity entity) {
        return format == AuditExportFormat.CSV ? toCsvRow(entity) : toNdjsonRow(entity);
    }

    private static String toCsvRow(AuditLogEntity entity) {
        return String.join(
                ",",
                Long.toString(entity.getId()),
                csvField(entity.getTraceId()),
                entity.getActorUserId() == null ? "" : Long.toString(entity.getActorUserId()),
                csvField(entity.getHttpMethod()),
                csvField(entity.getPath()),
                Integer.toString(entity.getStatusCode()),
                csvField(entity.getOutcome().name()),
                Long.toString(entity.getDurationMs()),
                csvField(entity.getOccurredAt().toString()));
    }

    private static String csvField(String value) {
        if (!value.contains(",") && !value.contains("\"") && !value.contains("\n") && !value.contains("\r")) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private String toNdjsonRow(AuditLogEntity entity) {
        return objectMapper.writeValueAsString(new AuditExportRow(
                entity.getId(),
                entity.getTraceId(),
                entity.getActorUserId(),
                entity.getHttpMethod(),
                entity.getPath(),
                entity.getStatusCode(),
                entity.getOutcome().name(),
                entity.getDurationMs(),
                entity.getOccurredAt().toString()));
    }

    private record AuditExportRow(
            long id,
            String traceId,
            Long actorUserId,
            String httpMethod,
            String path,
            int statusCode,
            String outcome,
            long durationMs,
            String occurredAt) {
    }
}