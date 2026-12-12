package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.request.dto.MediaTaskRequest;
import cn.tolim.righthand.request.dto.TaskAcceptedView;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.MEDIA_TASKS)
public class MediaTaskController {

    private static final String KIND_OPTION = "kind";
    private static final String CAPABILITY_OPTION = "capability";
    private static final String MEDIA_KIND = "media";
    private static final String MEDIA_ASYNC_KIND = "media-async";
    private static final long MEDIA_CANVAS_VERSION = 0L;

    private final TaskRepository taskRepository;
    private final TaskQueue taskQueue;

    public MediaTaskController(TaskRepository taskRepository, TaskQueue taskQueue) {
        this.taskRepository = taskRepository;
        this.taskQueue = taskQueue;
    }

    @PostMapping
    public ResponseEntity<TaskAcceptedView> create(@Valid @RequestBody MediaTaskRequest request) {
        ChannelCapability capability = mediaCapability(request.capability());
        Task task = new Task(Id.generate(), Id.of(request.canvasId()), MEDIA_CANVAS_VERSION, request.prompt(), null,
                request.modelId(), options(capability, request.options(), Boolean.TRUE.equals(request.async())),
                TaskStatus.PENDING, null, null, 0, Instant.now());
        taskRepository.save(task);
        taskQueue.enqueue(task.taskId());
        return ResponseEntity.accepted()
                .location(URI.create(ApiRoutes.MEDIA_TASKS + "/" + task.taskId().value()))
                .body(new TaskAcceptedView(task.taskId().value(), task.status().code()));
    }

    private static ChannelCapability mediaCapability(String code) {
        ChannelCapability capability = ChannelCapability.fromCode(code);
        // A media request must not be routable to the LLM agent path.
        Validate.isTrue(capability != ChannelCapability.LLM, CommunalErrorCode.INVALID_ARGUMENT, CAPABILITY_OPTION);
        return capability;
    }

    private static Map<String, Object> options(ChannelCapability capability, Map<String, Object> requested,
                                               boolean async) {
        Map<String, Object> options = new LinkedHashMap<>();
        if (requested != null) {
            options.putAll(requested);
        }
        // Routing keys are authoritative: a caller cannot turn a media task into another kind or capability.
        options.put(KIND_OPTION, async ? MEDIA_ASYNC_KIND : MEDIA_KIND);
        options.put(CAPABILITY_OPTION, capability.code());
        return options;
    }
}
