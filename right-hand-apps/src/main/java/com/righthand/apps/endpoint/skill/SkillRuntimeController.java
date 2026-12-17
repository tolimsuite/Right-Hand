package com.righthand.apps.endpoint.skill;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import com.righthand.skill.service.run.SkillInputValue;
import com.righthand.skill.service.skill.SkillLifecycleViews;
import com.righthand.skill.service.run.SkillRuntimeService;
import com.righthand.skill.service.style.StyleAnalysisService;
import com.righthand.support.error.ValidationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping(ApiPaths.API_PATH)
public class SkillRuntimeController {
    private static final long STREAM_TIMEOUT_MS = 300_000L;
    private static final long STREAM_POLL_NANOS = 200_000_000L;

    private final SkillRuntimeService skillRuntimeService;
    private final StyleAnalysisService styleAnalysisService;
    private final IdentityService identityService;
    private final ExecutorService streamExecutor;

    public SkillRuntimeController(
            SkillRuntimeService skillRuntimeService,
            StyleAnalysisService styleAnalysisService,
            IdentityService identityService,
            @Qualifier("skillRuntimeEventExecutor") ExecutorService streamExecutor) {
        this.skillRuntimeService = skillRuntimeService;
        this.styleAnalysisService = styleAnalysisService;
        this.identityService = identityService;
        this.streamExecutor = streamExecutor;
    }

    @GetMapping("/skill-runtime/catalog")
    @PreAuthorize("hasAuthority('skill:read')")
    public PageResponse<SkillLifecycleViews.SkillCatalogEntryView> catalog(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                skillRuntimeService.catalog(page, size, identityService.currentPrincipal()),
                view -> view);
    }

    @PostMapping("/skill-runtime/invoke")
    @PreAuthorize("hasAuthority('skill:execute')")
    public SkillLifecycleViews.SkillRuntimeRunView invoke(
            @Valid @RequestBody InvokeSkillRequest request) {
        return skillRuntimeService.invoke(
                request.skillCode(),
                request.modelCode(),
                request.clientRequestId(),
                request.input(),
                toInputValues(request.inputValues()),
                identityService.currentPrincipal());
    }

    @GetMapping("/skill-runtime/runs")
    @PreAuthorize("hasAuthority('skill:read')")
    public PageResponse<SkillLifecycleViews.SkillRuntimeRunView> history(
            @RequestParam(required = false) Long skillId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                skillRuntimeService.history(
                        page, size, skillId, status, identityService.currentPrincipal()),
                view -> view);
    }

    @GetMapping("/skill-runtime/runs/{runId}")
    @PreAuthorize("hasAuthority('skill:read')")
    public SkillLifecycleViews.SkillRuntimeRunView getRun(@PathVariable long runId) {
        return skillRuntimeService.getRun(runId, identityService.currentPrincipal());
    }

    @PostMapping("/skill-runtime/runs/{runId}/input")
    @PreAuthorize("hasAuthority('skill:execute')")
    public SkillLifecycleViews.SkillRuntimeRunView respond(
            @PathVariable long runId, @Valid @RequestBody RespondSkillInputRequest request) {
        return skillRuntimeService.respond(
                runId,
                request.requestId(),
                request.contextVersion(),
                request.schemaDigest(),
                toInputValues(request.values()),
                identityService.currentPrincipal());
    }

    @PostMapping("/skill-runtime/runs/{runId}/cancel")
    @PreAuthorize("hasAuthority('skill:execute')")
    public SkillLifecycleViews.SkillRuntimeRunView cancel(@PathVariable long runId) {
        return skillRuntimeService.cancel(runId, identityService.currentPrincipal());
    }

    @GetMapping("/skill-runtime/runs/{runId}/events")
    @PreAuthorize("hasAuthority('skill:read')")
    public SkillLifecycleViews.SkillRunEventSlice events(
            @PathVariable long runId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestParam(defaultValue = "100") int limit) {
        return skillRuntimeService.listEvents(
                runId, afterSeq, limit, identityService.currentPrincipal());
    }

    @GetMapping(path = "/skill-runtime/runs/{runId}/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('skill:read')")
    public SseEmitter streamEvents(
            @PathVariable long runId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventId) {
        long cursor = resolveCursor(afterSeq, lastEventId);
        LocalPrincipal actor = identityService.currentPrincipal();
        skillRuntimeService.getRun(runId, actor);
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        SkillRunEventStream stream = new SkillRunEventStream(emitter, runId, cursor, actor);
        stream.start();
        return emitter;
    }

    @PostMapping("/style-analysis")
    @PreAuthorize("hasAuthority('skill:execute')")
    public SkillLifecycleViews.StyleAnalysisView submitStyleAnalysis(
            @Valid @RequestBody SubmitStyleAnalysisRequest request) {
        return styleAnalysisService.submit(
                request.imageUrl(), request.requestId(), identityService.currentPrincipal());
    }

    @GetMapping("/style-analysis/active")
    @PreAuthorize("hasAuthority('skill:read')")
    public SkillLifecycleViews.StyleAnalysisView activeStyleAnalysis() {
        return styleAnalysisService.active(identityService.currentPrincipal());
    }

    @GetMapping("/style-analysis/{taskId}")
    @PreAuthorize("hasAuthority('skill:read')")
    public SkillLifecycleViews.StyleAnalysisView getStyleAnalysis(@PathVariable long taskId) {
        return styleAnalysisService.get(taskId, identityService.currentPrincipal());
    }

    private static long resolveCursor(long afterSeq, String lastEventId) {
        if (lastEventId != null && !lastEventId.isBlank()) {
            long parsed;
            try {
                parsed = Long.parseLong(lastEventId.trim());
            } catch (NumberFormatException exception) {
                throw new ValidationException(
                        "INVALID_LAST_EVENT_ID", "Last-Event-ID must be a non-negative integer.");
            }
            if (parsed < 0) {
                throw new ValidationException(
                        "INVALID_LAST_EVENT_ID", "Last-Event-ID must not be negative.");
            }
            return parsed;
        }
        if (afterSeq < 0) {
            throw new ValidationException("INVALID_AFTER_SEQ", "afterSeq must not be negative.");
        }
        return afterSeq;
    }

    private static List<SkillInputValue> toInputValues(List<SkillInputValueRequest> inputValues) {
        if (inputValues == null) {
            return List.of();
        }
        return inputValues.stream()
                .map(value -> new SkillInputValue(value.name(), value.value()))
                .toList();
    }

    private final class SkillRunEventStream implements Runnable {
        private final SseEmitter emitter;
        private final long runId;
        private final LocalPrincipal actor;
        private final AtomicBoolean closed = new AtomicBoolean();
        private long cursor;

        private SkillRunEventStream(
                SseEmitter emitter, long runId, long cursor, LocalPrincipal actor) {
            this.emitter = emitter;
            this.runId = runId;
            this.cursor = cursor;
            this.actor = actor;
            emitter.onCompletion(() -> closed.set(true));
            emitter.onError(error -> closed.set(true));
            emitter.onTimeout(() -> {
                closed.set(true);
                emitter.complete();
            });
        }

        private void start() {
            streamExecutor.execute(this);
        }

        @Override
        public void run() {
            try {
                while (!closed.get()) {
                    SkillLifecycleViews.SkillRunEventSlice slice =
                            skillRuntimeService.listEvents(runId, cursor, 100, actor);
                    for (SkillLifecycleViews.SkillRunEventView event : slice.items()) {
                        emitter.send(SseEmitter.event()
                                .id(Long.toString(event.seq()))
                                .name(event.eventType())
                                .data(event, MediaType.APPLICATION_JSON));
                        cursor = event.seq();
                    }
                    SkillLifecycleViews.SkillRuntimeRunView view =
                            skillRuntimeService.getRun(runId, actor);
                    if (isTerminal(view.run().status())) {
                        closed.set(true);
                        emitter.complete();
                        return;
                    }
                    if (slice.items().isEmpty() || !slice.hasMore()) {
                        LockSupport.parkNanos(STREAM_POLL_NANOS);
                    }
                }
            } catch (IOException exception) {
                closed.set(true);
                emitter.completeWithError(exception);
            } catch (IllegalStateException exception) {
                closed.set(true);
            }
        }

        private static boolean isTerminal(String status) {
            return "SUCCEEDED".equals(status) || "FAILED".equals(status) || "CANCELLED".equals(status);
        }
    }

    public record InvokeSkillRequest(
            @NotBlank @Size(max = 128) String skillCode,
            @Size(max = 128) String modelCode,
            @NotBlank @Size(max = 128) String clientRequestId,
            @NotBlank @Size(max = 100000) String input,
            @Valid List<@NotNull SkillInputValueRequest> inputValues) {
    }

    public record RespondSkillInputRequest(
            @Positive Long requestId,
            @Size(max = 64) String contextVersion,
            @Size(max = 64) String schemaDigest,
            @NotNull @Valid List<@NotNull SkillInputValueRequest> values) {
    }

    public record SkillInputValueRequest(
            @NotBlank @Size(max = 128) String name,
            @NotNull @Size(max = 2000) String value) {
    }

    public record SubmitStyleAnalysisRequest(
            @NotBlank @Size(max = 8192) String imageUrl,
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,64}") String requestId) {
    }
}
