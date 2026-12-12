package cn.tolim.righthand.agent;

import cn.tolim.righthand.agent.dto.ToolApprovalViewDto;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.ApiPaths;
import cn.tolim.righthand.communal.web.InternalAuth;
import cn.tolim.righthand.communal.web.RequestContextHolder;
import cn.tolim.righthand.communal.web.TraceHeaders;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.regex.Pattern;

public final class HttpToolApprovalGateway {

    private static final String RUNS_PATH = ApiPaths.PREFIX + "/runs";
    private static final String TOOL_APPROVALS_PATH = "/tool-approvals/";
    private static final String APPROVE_PATH = "/approve";
    private static final String REJECT_PATH = "/reject";
    private static final String NO_RESPONSE = "no response";
    private static final Set<String> STATUSES = Set.of("PENDING", "APPROVED", "REJECTED");
    // The token is concatenated into the Python URL path, so anything outside this alphabet never reaches the wire.
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[0-9A-Za-z_-]{1,128}");

    private final RestClient restClient;
    private final ObjectMapper mapper;
    private final String runsUri;
    private final String internalToken;

    public HttpToolApprovalGateway(RestClient restClient, String baseUrl, String internalToken) {
        this.restClient = Validate.notNull(restClient, "restClient");
        this.mapper = new ObjectMapper();
        String normalized = Validate.notBlank(baseUrl, "baseUrl");
        if (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        this.runsUri = normalized + RUNS_PATH;
        this.internalToken = internalToken == null ? "" : internalToken.strip();
    }

    public ToolApprovalViewDto approve(Id taskId, String token) {
        return decide(taskId, token, APPROVE_PATH);
    }

    public ToolApprovalViewDto reject(Id taskId, String token) {
        return decide(taskId, token, REJECT_PATH);
    }

    private ToolApprovalViewDto decide(Id taskId, String token, String decisionPath) {
        Validate.notNull(taskId, "taskId");
        String approvalToken = Validate.matches(token, "token", TOKEN_PATTERN);
        String uri = runsUri + "/" + taskId.value() + TOOL_APPROVALS_PATH + approvalToken + decisionPath;
        RawResponse response = post(uri);
        if (response.status() == HttpStatus.NOT_FOUND.value()) {
            throw new BizException(AgentErrorCode.TOOL_APPROVAL_NOT_FOUND, taskId.value(), approvalToken);
        }
        if (response.status() == HttpStatus.CONFLICT.value()) {
            throw new BizException(AgentErrorCode.TOOL_APPROVAL_DECIDED, taskId.value(), approvalToken);
        }
        if (response.status() != HttpStatus.OK.value()) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, response.status());
        }
        return read(taskId, approvalToken, response.body());
    }

    private RawResponse post(String uri) {
        try {
            RestClient.RequestBodySpec spec = restClient.post().uri(uri);
            if (!internalToken.isEmpty()) {
                spec.header(InternalAuth.TOKEN_HEADER, internalToken);
            }
            RequestContextHolder.currentOrEmpty()
                    .ifPresent(context -> spec.header(TraceHeaders.TRACE_ID, context.traceId()));
            return spec.accept(MediaType.APPLICATION_JSON)
                    .exchange((httpRequest, response) -> new RawResponse(response.getStatusCode().value(),
                            StreamUtils.copyToString(response.getBody(), StandardCharsets.UTF_8)));
        } catch (RestClientException exception) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, exception, NO_RESPONSE);
        }
    }

    private ToolApprovalViewDto read(Id taskId, String token, String body) {
        ToolApprovalViewDto view;
        try {
            view = mapper.readValue(body, ToolApprovalViewDto.class);
        } catch (JsonProcessingException exception) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, exception, "response");
        }
        if (!taskId.value().equals(view.taskId()) || !token.equals(view.token())) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, "response");
        }
        if (view.tool() == null || view.tool().isBlank() || view.argumentsDigest() == null
                || view.argumentsDigest().isBlank() || view.createdAt() == null || view.createdAt().isBlank()
                || !STATUSES.contains(view.status())) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, "response");
        }
        return view;
    }

    private record RawResponse(int status, String body) {
    }
}
