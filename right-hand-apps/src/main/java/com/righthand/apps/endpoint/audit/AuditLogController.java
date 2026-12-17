package com.righthand.apps.endpoint.audit;

import com.righthand.audit.domain.AuditOutcome;
import com.righthand.audit.service.AuditExportFormat;
import com.righthand.audit.service.AuditExportQuery;
import com.righthand.audit.service.AuditLogExportService;
import com.righthand.audit.service.AuditLogFilter;
import com.righthand.audit.service.AuditLogService;
import com.righthand.audit.service.AuditLogView;
import com.righthand.audit.service.AuditRetentionService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import com.righthand.support.error.ValidationException;
import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/audit-logs")
public class AuditLogController {
    private static final MediaType CSV_MEDIA_TYPE = MediaType.parseMediaType("text/csv;charset=UTF-8");
    private static final MediaType NDJSON_MEDIA_TYPE = MediaType.parseMediaType("application/x-ndjson");

    private final AuditLogService auditLogService;
    private final AuditLogExportService auditLogExportService;
    private final AuditRetentionService auditRetentionService;

    public AuditLogController(
            AuditLogService auditLogService,
            AuditLogExportService auditLogExportService,
            AuditRetentionService auditRetentionService) {
        this.auditLogService = auditLogService;
        this.auditLogExportService = auditLogExportService;
        this.auditRetentionService = auditRetentionService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('audit:read')")
    public PageResponse<AuditLogResponse> list(
            @RequestParam(required = false) Long actorUserId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) String httpMethod,
            @RequestParam(required = false) Integer statusCode,
            @RequestParam(required = false) String traceId,
            @RequestParam(required = false) String path,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AuditLogFilter filter = toFilter(
                actorUserId, action, outcome, httpMethod, statusCode, traceId, path, from, to);
        return PageResponse.from(
                auditLogService.list(filter, page, size), AuditLogController::toResponse);
    }

    @GetMapping("/{auditLogId}")
    @PreAuthorize("hasAuthority('audit:read')")
    public AuditLogResponse detail(@PathVariable long auditLogId) {
        return toResponse(auditLogService.detail(auditLogId));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('audit:read')")
    public ResponseEntity<StreamingResponseBody> export(
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) Long actorUserId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) String httpMethod,
            @RequestParam(required = false) Integer statusCode,
            @RequestParam(required = false) String traceId,
            @RequestParam(required = false) String path,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) Integer limit) {
        AuditExportFormat exportFormat = AuditExportFormat.parse(format);
        AuditExportQuery query = new AuditExportQuery(
                exportFormat,
                toFilter(actorUserId, action, outcome, httpMethod, statusCode, traceId, path, from, to),
                limit == null ? AuditExportQuery.DEFAULT_LIMIT : limit);
        StreamingResponseBody body = outputStream -> {
            Writer writer = new BufferedWriter(
                    new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
            auditLogExportService.export(query, writer);
            writer.flush();
        };
        return ResponseEntity.ok()
                .contentType(mediaType(exportFormat))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + fileName(exportFormat))
                .body(body);
    }

    @PostMapping("/retention/purge")
    @PreAuthorize("hasAuthority('audit:manage')")
    public RetentionPurgeResponse purgeRetention() {
        return new RetentionPurgeResponse(auditRetentionService.purgeExpired());
    }

    private static AuditLogFilter toFilter(
            Long actorUserId,
            String action,
            String outcome,
            String httpMethod,
            Integer statusCode,
            String traceId,
            String path,
            String from,
            String to) {
        return new AuditLogFilter(
                actorUserId,
                action,
                outcome == null || outcome.isBlank() ? null : AuditOutcome.parse(outcome),
                httpMethod,
                statusCode,
                traceId,
                path,
                parseInstant(from, "from"),
                parseInstant(to, "to"));
    }

    private static Instant parseInstant(String value, String parameter) {
        if (value == null) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException exception) {
            throw new ValidationException("INVALID_TIME", parameter + " must be an ISO-8601 instant.");
        }
    }

    private static MediaType mediaType(AuditExportFormat format) {
        return switch (format) {
            case CSV -> CSV_MEDIA_TYPE;
            case NDJSON -> NDJSON_MEDIA_TYPE;
        };
    }

    private static String fileName(AuditExportFormat format) {
        return switch (format) {
            case CSV -> "audit-logs.csv";
            case NDJSON -> "audit-logs.ndjson";
        };
    }

    private static AuditLogResponse toResponse(AuditLogView view) {
        return new AuditLogResponse(
                view.id(),
                view.traceId(),
                view.actorUserId(),
                view.httpMethod(),
                view.path(),
                view.action(),
                view.statusCode(),
                view.outcome().name(),
                view.durationMs(),
                view.occurredAt());
    }

    public record AuditLogResponse(
            long id,
            String traceId,
            Long actorUserId,
            String httpMethod,
            String path,
            String action,
            int statusCode,
            String outcome,
            long durationMs,
            Instant occurredAt) {
    }

    public record RetentionPurgeResponse(long deletedRows) {
    }
}
