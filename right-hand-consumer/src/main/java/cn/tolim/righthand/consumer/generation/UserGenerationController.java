package cn.tolim.righthand.consumer.generation;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.generation.dto.GenerationRequests;
import cn.tolim.righthand.application.core.generation.service.GenerationInvocationContext;
import cn.tolim.righthand.application.core.generation.service.GenerationStreamSink;
import cn.tolim.righthand.application.core.generation.service.IGenericGenerationFacade;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.communal.integration.json.JsonSafeId;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/generation")
@RequiredArgsConstructor
@Tag(name = "General generation")
public class UserGenerationController {
    private static final long SSE_TIMEOUT_MILLIS = 15L * 60L * 1000L;
    private final IGenericGenerationFacade generationFacade;
    private final cn.tolim.righthand.application.core.media.service.IMediaGenerationService mediaGenerationService;

    @PostMapping(value = "/text", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            summary = "General text generation",
            description =
                    "Non-streaming creation of a unified text media task that returns task status; optionally links a canvas node; multimodal content accepts only authorized resource IDs.")
    public AjaxResult text(@Valid @RequestBody GenerationRequests.Text request) {
        request.setStream(Boolean.FALSE);
        return AjaxResult.success(
                generationFacade.submitText(request, GenerationInvocationContext.user(SecurityUtils.getUserId())));
    }

    @PostMapping("/text/quote")
    @Operation(
            summary = "General text generation quote",
            description =
                    "Performs read-only resolution of existing sessions, canvas text references, and registered assets from the formal text request; does not create sessions, tasks, or canvas leases.")
    public AjaxResult textQuote(@Valid @RequestBody GenerationRequests.Text request) {
        request.setStream(Boolean.FALSE);
        return AjaxResult.success(
                generationFacade.quoteText(request, GenerationInvocationContext.user(SecurityUtils.getUserId())));
    }

    @PostMapping(value = "/text", params = "stream=true", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @CryptoIgnore
    @Operation(
            summary = "General text streaming generation",
            description =
                    "Optionally associates with a canvas node; SSE returns prepared, delta, reasoning_delta, done, detached, or failed events.")
    public ResponseEntity<SseEmitter> textStream(@Valid @RequestBody GenerationRequests.Text request) {
        request.setStream(Boolean.TRUE);
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MILLIS);
        AtomicBoolean closed = new AtomicBoolean(false);
        emitter.onCompletion(() -> closed.set(true));
        emitter.onTimeout(() -> closed.set(true));
        emitter.onError(error -> closed.set(true));
        try {
            generationFacade.generateTextStream(
                    request,
                    GenerationInvocationContext.user(SecurityUtils.getUserId()),
                    new EmitterSink(emitter, closed));
        } catch (RuntimeException error) {
            log.error(Messages.get("log.consumer.generation.user_generation_controller.1"), error);
            send(emitter, closed, "failed", Map.of("message", "请求失败"), true);
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.TEXT_EVENT_STREAM);
        headers.setCacheControl("no-cache");
        headers.set("X-Accel-Buffering", "no");
        headers.setConnection("keep-alive");
        return ResponseEntity.ok().headers(headers).body(emitter);
    }

    @PostMapping("/image")
    @Operation(
            summary = "General image generation",
            description =
                    "Creates a unified image media task and optionally associates it with a canvas node; reference assets are authorized in bulk by workspace resource ID while preserving request order.")
    public AjaxResult image(@Valid @RequestBody GenerationRequests.Image request) {
        return AjaxResult.success(
                generationFacade.submitImage(request, GenerationInvocationContext.user(SecurityUtils.getUserId())));
    }

    @PostMapping("/image/quote")
    @Operation(
            summary = "General image generation quote",
            description =
                    "Returns a read-only quote using the same model, capabilities, business bindings, and image editing parameters as a formal submission, without creating a task or occupying canvas nodes.")
    public AjaxResult imageQuote(@Valid @RequestBody GenerationRequests.Image request) {
        return AjaxResult.success(
                generationFacade.quoteImage(request, GenerationInvocationContext.user(SecurityUtils.getUserId())));
    }

    @PostMapping("/video")
    @Operation(
            summary = "General video generation",
            description =
                    "Creates a unified video media task and optionally links a canvas node; the first frame, last frame, and reference assets are ultimately validated by the model capability contract.")
    public AjaxResult video(@Valid @RequestBody GenerationRequests.Video request) {
        return AjaxResult.success(
                generationFacade.submitVideo(request, GenerationInvocationContext.user(SecurityUtils.getUserId())));
    }

    @PostMapping("/video/quote")
    @Operation(
            summary = "General video generation quote",
            description =
                    "Performs read-only resolution of model capabilities and registered assets from the formal video request; does not create sessions, tasks, or canvas leases.")
    public AjaxResult videoQuote(@Valid @RequestBody GenerationRequests.Video request) {
        return AjaxResult.success(
                generationFacade.quoteVideo(request, GenerationInvocationContext.user(SecurityUtils.getUserId())));
    }

    @PostMapping("/sessions/messages")
    @Operation(
            summary = "General generation session history",
            description =
                    "Reads the current user's general generation session by message sequence cursor; content blocks are loaded in batches and kept in order.")
    public AjaxResult history(@Valid @RequestBody GenerationRequests.HistoryQuery request) {
        return AjaxResult.success(generationFacade.history(
                request.getSessionId(),
                request.getBeforeSeq(),
                request.getLimit(),
                GenerationInvocationContext.user(SecurityUtils.getUserId())));
    }

    @PostMapping("/sessions/list")
    @Operation(summary = "List the caller's general generation sessions")
    public AjaxResult sessions(@Valid @RequestBody GenerationRequests.SessionListQuery request) {
        return AjaxResult.success(generationFacade.sessions(
                request.getPageNum(),
                request.getPageSize(),
                GenerationInvocationContext.user(SecurityUtils.getUserId())));
    }

    @PostMapping("/task/status")
    @Operation(
            summary = "General generation task status",
            description = "Returns only the current signed-in user's own unified media tasks.")
    public AjaxResult task(@Valid @RequestBody GenerationRequests.TaskStatusQuery request) {
        return AjaxResult.success(generationFacade.task(
                request.getTaskId(), GenerationInvocationContext.user(SecurityUtils.getUserId())));
    }

    @PostMapping("/text/cancel")
    @Operation(
            summary = "Cancels the current user's text generation task",
            description =
                    "Accepted OpenAI asynchronous tasks have their terminal state confirmed by the provider; billing settles through the media task.")
    public AjaxResult cancelText(@Valid @RequestBody GenerationRequests.TaskStatusQuery request) {
        Long userId = SecurityUtils.getUserId();
        mediaGenerationService.cancelTextTask(request.getTaskId(), userId);
        return AjaxResult.success(generationFacade.task(request.getTaskId(), GenerationInvocationContext.user(userId)));
    }

    private static final class EmitterSink implements GenerationStreamSink {
        private final SseEmitter emitter;
        private final AtomicBoolean closed;

        private EmitterSink(SseEmitter emitter, AtomicBoolean closed) {
            this.emitter = emitter;
            this.closed = closed;
        }

        @Override
        public void onPrepared(long taskId, Long sessionId, Long messageId) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("taskId", JsonSafeId.value(taskId));
            data.put("sessionId", JsonSafeId.value(sessionId));
            data.put("messageId", JsonSafeId.value(messageId));
            send(emitter, closed, "prepared", data, false);
        }

        @Override
        public void onDelta(String content) {
            send(emitter, closed, "delta", Map.of("content", content), false);
        }

        @Override
        public void onPublicReasoningSummaryDelta(String content) {
            send(
                    emitter,
                    closed,
                    "reasoning_delta",
                    Map.of("content", content, "reasoningKind", "PUBLIC_SUMMARY"),
                    false);
        }

        @Override
        public void onDone(String fullText) {
            send(emitter, closed, "done", Map.of("content", fullText), true);
        }

        @Override
        public void onDetached(long taskId) {
            send(emitter, closed, "detached", Map.of("taskId", JsonSafeId.value(taskId)), true);
        }

        @Override
        public void onFailed(String message) {
            send(emitter, closed, "failed", Map.of("message", message), true);
        }
    }

    private static void send(SseEmitter emitter, AtomicBoolean closed, String event, Object data, boolean complete) {
        if (closed.get()) return;
        try {
            emitter.send(SseEmitter.event().name(event).data(data));
            if (complete && closed.compareAndSet(false, true)) emitter.complete();
        } catch (IOException error) {
            closed.set(true);
            emitter.completeWithError(error);
        }
    }
}
