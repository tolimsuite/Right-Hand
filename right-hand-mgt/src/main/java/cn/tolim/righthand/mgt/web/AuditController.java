package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.TimeRange;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.audit.AuditEvent;
import cn.tolim.righthand.domain.audit.AuditRepository;
import cn.tolim.righthand.request.dto.AuditEventView;
import cn.tolim.righthand.request.dto.AuditEventsView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Function;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.V1 + "/audit")
public class AuditController {

    private static final int DEFAULT_LIMIT = 100;
    private static final int MAX_LIMIT = 500;
    private static final Duration DEFAULT_RANGE = Duration.ofHours(24);

    private final AuditRepository auditRepository;

    public AuditController(AuditRepository auditRepository) {
        this.auditRepository = auditRepository;
    }

    @Operation(summary = "查询审计日志")
    @GetMapping
    public AuditEventsView query(@RequestParam(name = "from", required = false) String from,
                                 @RequestParam(name = "to", required = false) String to,
                                 @RequestParam(name = "limit", defaultValue = "100") String limit) {
        Instant end = to == null ? Instant.now() : parseInstant(to, "to");
        Instant start = from == null ? end.minus(DEFAULT_RANGE) : parseInstant(from, "from");
        TimeRange range = new TimeRange(start, end);
        int cappedLimit = Math.min(parseNumber(limit, "limit", Integer::parseInt), MAX_LIMIT);
        Validate.range(cappedLimit, "limit", 1, MAX_LIMIT);
        List<AuditEvent> events = auditRepository.findByTimeRange(range, cappedLimit);
        return new AuditEventsView(events.stream().map(AuditController::toView).toList(), cappedLimit);
    }

    private static Instant parseInstant(String raw, String field) {
        try {
            return Instant.parse(raw);
        } catch (DateTimeParseException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }

    private static AuditEventView toView(AuditEvent event) {
        return new AuditEventView(event.eventId().value(), event.code(), event.actorId(),
                event.occurredAt().toString(), event.details());
    }
}
