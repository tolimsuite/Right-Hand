package com.righthand.server.endpoint;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.runtime.service.RuntimeCatalogService;
import com.righthand.runtime.service.RuntimeExecutionService;
import com.righthand.runtime.service.RuntimeTestGrantService;
import com.righthand.runtime.service.RuntimeViews;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import com.righthand.support.error.ValidationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.Map;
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
@RequestMapping(ApiPaths.API_V1)
public class RuntimeController {
    private static final long STREAM_TIMEOUT_MS = 300_000L;
    private static final long STREAM_POLL_NANOS = 200_000_000L;

    private final RuntimeExecutionService runtimeExecutionService;
    private final RuntimeCatalogService runtimeCatalogService;
    private final RuntimeTestGrantService runtimeTestGrantService;
    private final IdentityService identityService;
    private final ExecutorService streamExecutor;

    public RuntimeController(
            RuntimeExecutionService runtimeExecutionService,
            RuntimeCatalogService runtimeCatalogService,
            RuntimeTestGrantService runtimeTestGrantService,
            IdentityService identityService,
            @Qualifier("runtimeEventExecutor") ExecutorService streamExecutor) {
        this.runtimeExecutionService = runtimeExecutionService;
        this.runtimeCatalogService = runtimeCatalogService;
        this.runtimeTestGrantService = runtimeTestGrantService;
        this.identityService = identityService;
        this.streamExecutor = streamExecutor;
    }

    @PostMapping("/runtime/test-grants")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeTestGrantView createTestGrant(
            @Valid @RequestBody CreateTestGrantRequest request) {
        return runtimeTestGrantService.createGrant(
                request.adminUserId(), request.memberType(), request.memberId(),
                request.draftDigest(), identityService.currentPrincipal());
    }

    @GetMapping("/runtime/test-grants/{grantId}")
    @PreAuthorize("hasAuthority('runtime:read')")
    public RuntimeViews.RuntimeTestGrantView getTestGrant(@PathVariable long grantId) {
        return runtimeTestGrantService.getGrant(grantId, identityService.currentPrincipal());
    }

    @GetMapping("/runtime/catalog/groups")
    @PreAuthorize("hasAuthority('runtime:read')")
    public PageResponse<RuntimeViews.RuntimeCatalogGroupView> catalogGroups(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                runtimeCatalogService.listGroups(page, size, identityService.currentPrincipal()),
                view -> view);
    }

    @GetMapping("/runtime/catalog/groups/{groupCode}/members")
    @PreAuthorize("hasAuthority('runtime:read')")
    public PageResponse<RuntimeViews.RuntimeCatalogMemberView> catalogMembers(
            @PathVariable String groupCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                runtimeCatalogService.listMembers(
                        groupCode, page, size, identityService.currentPrincipal()),
                view -> view);
    }

    @GetMapping("/runtime/catalog/groups/{groupCode}/models")
    @PreAuthorize("hasAuthority('runtime:read')")
    public PageResponse<RuntimeViews.RuntimeCatalogModelView> catalogModels(
            @PathVariable String groupCode,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                runtimeCatalogService.listModels(
                        groupCode, page, size, identityService.currentPrincipal()),
                view -> view);
    }

    @PostMapping("/runtime/invoke")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeRunView invoke(@Valid @RequestBody RuntimeInvokeRequest request) {
        return runtimeExecutionService.invoke(
                request.memberType(), request.memberCode(), request.clientRequestId(),
                request.modelCode(), request.capabilityCode(), request.prompt(), request.input(),
                request.parentRunId(), request.projectId(), request.episodeId(),
                request.workspaceId(), request.grantId(), identityService.currentPrincipal());
    }

    @GetMapping("/runtime/runs")
    @PreAuthorize("hasAuthority('runtime:read')")
    public PageResponse<RuntimeViews.RuntimeRunView> history(
            @RequestParam(required = false) String memberType,
            @RequestParam(required = false) String memberCode,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                runtimeExecutionService.history(
                        page, size, memberType, memberCode, status,
                        identityService.currentPrincipal()),
                view -> view);
    }

    @GetMapping("/runtime/runs/{runId}")
    @PreAuthorize("hasAuthority('runtime:read')")
    public RuntimeViews.RuntimeRunView getRun(@PathVariable long runId) {
        return runtimeExecutionService.getRun(runId, identityService.currentPrincipal());
    }

    @PostMapping("/runtime/runs/{runId}/cancel")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeRunView cancel(@PathVariable long runId) {
        return runtimeExecutionService.cancel(runId, identityService.currentPrincipal());
    }

    @PostMapping("/runtime/runs/{runId}/input")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeRunView respond(
            @PathVariable long runId, @Valid @RequestBody RuntimeInputRespondRequest request) {
        return runtimeExecutionService.respond(
                runId, request.values(), request.answer(), identityService.currentPrincipal());
    }

    @GetMapping("/runtime/runs/{runId}/events")
    @PreAuthorize("hasAuthority('runtime:read')")
    public RuntimeViews.RuntimeRunEventSlice events(
            @PathVariable long runId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestParam(defaultValue = "100") int limit) {
        return runtimeExecutionService.listEvents(
                runId, afterSeq, limit, identityService.currentPrincipal());
    }

    @GetMapping(path = "/runtime/runs/{runId}/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('runtime:read')")
    public SseEmitter streamEvents(
            @PathVariable long runId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventId) {
        return openStream(runId, afterSeq, lastEventId);
    }

    @GetMapping("/runtime/delegated/runs/{runId}")
    @PreAuthorize("hasAuthority('runtime:read')")
    public RuntimeViews.RuntimeRunView delegatedRun(@PathVariable long runId) {
        return runtimeExecutionService.getRun(runId, identityService.currentPrincipal());
    }

    @PostMapping("/runtime/delegated/runs/{runId}/input")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeRunView delegatedRespond(
            @PathVariable long runId, @Valid @RequestBody RuntimeInputRespondRequest request) {
        return runtimeExecutionService.respond(
                runId, request.values(), request.answer(), identityService.currentPrincipal());
    }

    @GetMapping("/runtime/delegated/runs/{runId}/events")
    @PreAuthorize("hasAuthority('runtime:read')")
    public RuntimeViews.RuntimeRunEventSlice delegatedEvents(
            @PathVariable long runId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestParam(defaultValue = "100") int limit) {
        return runtimeExecutionService.listEvents(
                runId, afterSeq, limit, identityService.currentPrincipal());
    }

    @GetMapping(path = "/runtime/delegated/runs/{runId}/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasAuthority('runtime:read')")
    public SseEmitter delegatedStreamEvents(
            @PathVariable long runId,
            @RequestParam(defaultValue = "0") long afterSeq,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventId) {
        return openStream(runId, afterSeq, lastEventId);
    }

    @PostMapping("/runtime/delegated/runs/{runId}/cancel")
    @PreAuthorize("hasAuthority('runtime:execute')")
    public RuntimeViews.RuntimeRunView delegatedCancel(@PathVariable long runId) {
        return runtimeExecutionService.cancel(runId, identityService.currentPrincipal());
    }

    private SseEmitter openStream(long runId, long afterSeq, String lastEventId) {
        long cursor = resolveCursor(afterSeq, lastEventId);
        LocalPrincipal actor = identityService.currentPrincipal();
        runtimeExecutionService.getRun(runId, actor);
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        RuntimeRunEventStream stream = new RuntimeRunEventStream(emitter, runId, cursor, actor);
        streamExecutor.execute(stream);
        return emitter;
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

    private final class RuntimeRunEventStream implements Runnable {
        private final SseEmitter emitter;
        private final long runId;
        private final LocalPrincipal actor;
        private final AtomicBoolean closed = new AtomicBoolean();
        private long cursor;

        private RuntimeRunEventStream(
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

        @Override
        public void run() {
            try {
                while (!closed.get()) {
                    RuntimeViews.RuntimeRunEventSlice slice =
                            runtimeExecutionService.listEvents(runId, cursor, 100, actor);
                    for (RuntimeViews.RuntimeRunEventView event : slice.items()) {
                        emitter.send(SseEmitter.event()
                                .id(Long.toString(event.seq()))
                                .name(event.eventType())
                                .data(event, MediaType.APPLICATION_JSON));
                        cursor = event.seq();
                    }
                    RuntimeViews.RuntimeRunView view =
                            runtimeExecutionService.getRun(runId, actor);
                    if (isTerminal(view.status())) {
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

    public record CreateTestGrantRequest(
            @NotNull @Positive Long adminUserId,
            @NotBlank @Pattern(regexp = "SKILL|AGENT") String memberType,
            @NotNull @Positive Long memberId,
            @NotBlank @Size(max = 64) String draftDigest) {
    }

    public record RuntimeInvokeRequest(
            @NotBlank @Pattern(regexp = "SKILL|AGENT") String memberType,
            @NotBlank @Size(max = 128) String memberCode,
            @NotBlank @Size(max = 64) String clientRequestId,
            @Size(max = 128) String modelCode,
            @Size(max = 100) String capabilityCode,
            @Size(max = 100000) String prompt,
            @Size(max = 64) Map<String, String> input,
            @Positive Long parentRunId,
            @Positive Long projectId,
            @Min(0) Long episodeId,
            @Positive Long workspaceId,
            @Positive Long grantId) {
    }

    public record RuntimeInputRespondRequest(
            @Size(max = 64) Map<String, String> values,
            @Size(max = 100000) String answer) {
    }
}
