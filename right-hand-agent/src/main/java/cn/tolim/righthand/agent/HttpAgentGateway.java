package cn.tolim.righthand.agent;

import cn.tolim.righthand.agent.dto.CheckpointArtifactDto;
import cn.tolim.righthand.agent.dto.RunDeltaEventDto;
import cn.tolim.righthand.agent.dto.RunRequestDto;
import cn.tolim.righthand.agent.dto.RunResponseDto;
import cn.tolim.righthand.agent.dto.TaskCheckpointDto;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.ApiPaths;
import cn.tolim.righthand.communal.web.InternalAuth;
import cn.tolim.righthand.communal.web.RequestContextHolder;
import cn.tolim.righthand.communal.web.TraceHeaders;
import cn.tolim.righthand.domain.task.AgentDeltaChannel;
import cn.tolim.righthand.domain.task.AgentDeltaListener;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.AgentRunResult;
import cn.tolim.righthand.domain.task.CheckpointArtifact;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class HttpAgentGateway implements AgentGateway {

    private static final String RUNS_PATH = ApiPaths.PREFIX + "/runs";
    private static final String STREAM_SUFFIX = "/stream";
    private static final String CANCEL_PATH = "/cancel";
    private static final String NO_RESPONSE = "no response";
    private static final String EVENT_DELTA = "run.delta";
    private static final String EVENT_COMPLETED = "run.completed";

    private final RestClient restClient;
    private final ObjectMapper mapper;
    private final AgentResponseValidator validator;
    private final String runsUri;
    private final String streamUri;
    private final String internalToken;

    public HttpAgentGateway(RestClient restClient, String baseUrl, String internalToken) {
        this.restClient = Validate.notNull(restClient, "restClient");
        this.mapper = new ObjectMapper();
        this.validator = new AgentResponseValidator();
        this.runsUri = runsUri(Validate.notBlank(baseUrl, "baseUrl"));
        this.streamUri = runsUri + STREAM_SUFFIX;
        this.internalToken = internalToken == null ? "" : internalToken.strip();
    }

    @Override
    public AgentRunResult run(Task task, TaskCheckpoint resumeFrom) {
        RunRequestDto request = toRequest(task, resumeFrom);
        RawResponse response = post(request);
        if (response.status() == HttpStatus.CONFLICT.value()) {
            throw new BizException(AgentErrorCode.RUN_IN_PROGRESS, task.taskId().value());
        }
        if (response.status() != HttpStatus.OK.value()) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, response.status());
        }
        return validator.validate(request, readResponse(response.body()));
    }

    @Override
    public AgentRunResult runStreaming(Task task, TaskCheckpoint resumeFrom, AgentDeltaListener listener) {
        Validate.notNull(listener, "listener");
        RunRequestDto request = toRequest(task, resumeFrom);
        String body = writeRequest(request);
        try {
            return post(streamUri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.TEXT_EVENT_STREAM)
                    .body(body)
                    .exchange((httpRequest, response) -> {
                        int status = response.getStatusCode().value();
                        if (status == HttpStatus.CONFLICT.value()) {
                            throw new BizException(AgentErrorCode.RUN_IN_PROGRESS, task.taskId().value());
                        }
                        if (status != HttpStatus.OK.value()) {
                            throw new BizException(AgentErrorCode.REQUEST_FAILED, status);
                        }
                        return readEventStream(response.getBody(), request, listener);
                    });
        } catch (RestClientException exception) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, exception, NO_RESPONSE);
        }
    }

    @Override
    public void cancel(Id taskId) {
        int status = postCancel(Validate.notNull(taskId, "taskId").value());
        if (status == HttpStatus.NO_CONTENT.value() || status == HttpStatus.NOT_FOUND.value()) {
            return;
        }
        if (status == HttpStatus.CONFLICT.value()) {
            throw new BizException(AgentErrorCode.CANCELLATION_REJECTED, taskId.value());
        }
        throw new BizException(AgentErrorCode.REQUEST_FAILED, status);
    }

    private int postCancel(String taskId) {
        try {
            return post(runsUri + "/" + taskId + CANCEL_PATH)
                    .accept(MediaType.APPLICATION_JSON)
                    .exchange((httpRequest, response) -> response.getStatusCode().value());
        } catch (RestClientException exception) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, exception, NO_RESPONSE);
        }
    }

    private RawResponse post(RunRequestDto request) {
        String body = writeRequest(request);
        try {
            return post(runsUri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((httpRequest, response) -> new RawResponse(response.getStatusCode().value(),
                            StreamUtils.copyToString(response.getBody(), StandardCharsets.UTF_8)));
        } catch (RestClientException exception) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, exception, NO_RESPONSE);
        }
    }

    private RestClient.RequestBodySpec post(String uri) {
        RestClient.RequestBodySpec spec = restClient.post().uri(uri);
        if (!internalToken.isEmpty()) {
            spec.header(InternalAuth.TOKEN_HEADER, internalToken);
        }
        RequestContextHolder.currentOrEmpty()
                .ifPresent(context -> spec.header(TraceHeaders.TRACE_ID, context.traceId()));
        return spec;
    }

    private String writeRequest(RunRequestDto request) {
        try {
            return mapper.writeValueAsString(request);
        } catch (JsonProcessingException exception) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, exception, "request");
        }
    }

    private AgentRunResult readEventStream(InputStream body, RunRequestDto request, AgentDeltaListener listener) {
        Validate.notNull(body, "body");
        StreamState state = new StreamState();
        String event = null;
        StringBuilder data = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    dispatch(event, data, request, listener, state);
                    event = null;
                    data.setLength(0);
                    continue;
                }
                if (line.startsWith(":")) {
                    continue;
                }
                if (line.startsWith("event:")) {
                    event = line.substring("event:".length()).trim();
                } else if (line.startsWith("data:")) {
                    if (!data.isEmpty()) {
                        data.append('\n');
                    }
                    data.append(line.substring("data:".length()).trim());
                }
            }
            dispatch(event, data, request, listener, state);
        } catch (IOException exception) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, exception, "stream");
        }
        if (state.completed == null) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, "stream");
        }
        return validator.validate(request, state.completed);
    }

    private void dispatch(String event, StringBuilder data, RunRequestDto request,
                          AgentDeltaListener listener, StreamState state) {
        if (event == null || data.isEmpty()) {
            return;
        }
        String payload = data.toString();
        switch (event) {
            case EVENT_DELTA -> applyDelta(payload, request, listener, state);
            case EVENT_COMPLETED -> {
                if (state.completed != null) {
                    throw new BizException(AgentErrorCode.INVALID_RESPONSE, "stream");
                }
                state.completed = readResponse(payload);
            }
            default -> {
            }
        }
    }

    private void applyDelta(String payload, RunRequestDto request, AgentDeltaListener listener,
                            StreamState state) {
        RunDeltaEventDto delta;
        try {
            delta = mapper.readValue(payload, RunDeltaEventDto.class);
        } catch (JsonProcessingException exception) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, exception, "stream");
        }
        if (!request.taskId().equals(delta.taskId()) || delta.seq() == null) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, "stream");
        }
        long expected = state.lastSeq + 1;
        if (delta.seq() != expected) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, "stream");
        }
        AgentDeltaChannel channel = AgentDeltaChannel.fromWire(delta.channel())
                .orElseThrow(() -> new BizException(AgentErrorCode.INVALID_RESPONSE, "stream"));
        if (delta.delta() == null || delta.delta().isEmpty()) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, "stream");
        }
        state.lastSeq = expected;
        listener.onDelta(channel, delta.delta());
    }

    private RunResponseDto readResponse(String body) {
        try {
            return mapper.readValue(body, RunResponseDto.class);
        } catch (JsonProcessingException exception) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, exception, "response");
        } catch (BizException exception) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, exception, "response");
        }
    }

    private static RunRequestDto toRequest(Task task, TaskCheckpoint resumeFrom) {
        return new RunRequestDto(task.taskId().value(), task.canvasId().value(), task.canvasVersion(),
                task.prompt(), task.options(), toDto(resumeFrom));
    }

    private static TaskCheckpointDto toDto(TaskCheckpoint checkpoint) {
        if (checkpoint == null) {
            return null;
        }
        List<CheckpointArtifactDto> artifacts = checkpoint.artifacts().stream()
                .map(HttpAgentGateway::toDto)
                .toList();
        return new TaskCheckpointDto(checkpoint.providerTaskIds(), artifacts, checkpoint.resumeToken(),
                checkpoint.updatedAt().toString());
    }

    private static CheckpointArtifactDto toDto(CheckpointArtifact artifact) {
        return new CheckpointArtifactDto(artifact.uri(), artifact.sha256(), artifact.sizeBytes());
    }

    private static String runsUri(String baseUrl) {
        String normalized = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return normalized + RUNS_PATH;
    }

    private record RawResponse(int status, String body) {
    }

    private static final class StreamState {

        private long lastSeq;
        private RunResponseDto completed;
    }
}
