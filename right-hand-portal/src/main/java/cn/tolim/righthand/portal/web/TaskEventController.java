package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.sse.stream.SseBroadcastService;
import cn.tolim.righthand.sse.stream.SseCursor;
import cn.tolim.righthand.sse.stream.SseHeaders;
import cn.tolim.righthand.sse.event.TaskSnapshotData;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Duration;
import java.time.Instant;
import cn.tolim.righthand.request.web.ApiRoutes;
import cn.tolim.righthand.request.web.SseCursorGoneException;

@RestController
@RequestMapping(ApiRoutes.TASKS)
public class TaskEventController {

    private static final long EMITTER_TIMEOUT_MILLIS = Duration.ofMinutes(30).toMillis();

    private final TaskRepository taskRepository;
    private final SseBroadcastService broadcastService;

    public TaskEventController(TaskRepository taskRepository, SseBroadcastService broadcastService) {
        this.taskRepository = taskRepository;
        this.broadcastService = broadcastService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "task.snapshot first, then retained events in sequence order",
                    content = @Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE,
                            schema = @Schema(implementation = SseEmitter.class))),
            @ApiResponse(responseCode = "400", description = "taskId or replay cursor is invalid",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = cn.tolim.righthand.communal.web.ApiResponse.class))),
            @ApiResponse(responseCode = "404", description = "task not found",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = cn.tolim.righthand.communal.web.ApiResponse.class))),
            @ApiResponse(responseCode = "410", description = "replay cursor precedes the retained window",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = cn.tolim.righthand.communal.web.ApiResponse.class))),
            @ApiResponse(responseCode = "500", description = "unexpected server error",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = cn.tolim.righthand.communal.web.ApiResponse.class)))
    })
    @Operation(summary = "订阅任务 SSE 事件流")
    @GetMapping(path = "/{taskId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> stream(
            @PathVariable("taskId") String taskId,
            @RequestHeader(name = SseCursor.LAST_EVENT_ID_HEADER, required = false) String lastEventIdHeader,
            @RequestParam(name = SseCursor.AFTER_PARAMETER, required = false) String after) {
        Id taskIdValue = Id.of(taskId);
        Task task = taskRepository.findById(taskIdValue)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, taskId));
        long lastEventId = SseCursor.resolve(after, lastEventIdHeader);
        long earliestSeq = broadcastService.earliestSeq(taskIdValue);
        // The event right after the cursor must still be retained, otherwise the replay has a gap.
        if (earliestSeq > 0 && lastEventId > SseCursor.NO_CURSOR && lastEventId < earliestSeq - 1) {
            throw new SseCursorGoneException(earliestSeq);
        }
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MILLIS);
        broadcastService.stream(taskIdValue, emitter, lastEventId,
                new TaskSnapshotData(taskIdValue, task.status(), null, Instant.now()));
        return ResponseEntity.ok().headers(SseHeaders.streamHeaders()).body(emitter);
    }
}
