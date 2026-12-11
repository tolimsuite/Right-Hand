package cn.tolim.righthand.agent;

import cn.tolim.righthand.agent.api.CheckpointArtifactDto;
import cn.tolim.righthand.agent.api.RunRequestDto;
import cn.tolim.righthand.agent.api.RunResponseDto;
import cn.tolim.righthand.agent.api.TaskCheckpointDto;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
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

import java.nio.charset.StandardCharsets;
import java.util.List;

public final class HttpAgentGateway implements AgentGateway {

    private static final String RUNS_PATH = "/v1/runs";
    private static final String CANCEL_PATH = "/cancel";
    private static final String NO_RESPONSE = "no response";

    private final RestClient restClient;
    private final ObjectMapper mapper;
    private final AgentResponseValidator validator;
    private final String runsUri;

    public HttpAgentGateway(RestClient restClient, String baseUrl) {
        this.restClient = Validate.notNull(restClient, "restClient");
        this.mapper = new ObjectMapper();
        this.validator = new AgentResponseValidator();
        this.runsUri = runsUri(Validate.notBlank(baseUrl, "baseUrl"));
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
            return restClient.post()
                    .uri(runsUri + "/" + taskId + CANCEL_PATH)
                    .accept(MediaType.APPLICATION_JSON)
                    .exchange((httpRequest, response) -> response.getStatusCode().value());
        } catch (RestClientException exception) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, exception, NO_RESPONSE);
        }
    }

    private RawResponse post(RunRequestDto request) {
        String body;
        try {
            body = mapper.writeValueAsString(request);
        } catch (JsonProcessingException exception) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, exception, "request");
        }
        try {
            return restClient.post()
                    .uri(runsUri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((httpRequest, response) -> new RawResponse(response.getStatusCode().value(),
                            StreamUtils.copyToString(response.getBody(), StandardCharsets.UTF_8)));
        } catch (RestClientException exception) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, exception, NO_RESPONSE);
        }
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
}
