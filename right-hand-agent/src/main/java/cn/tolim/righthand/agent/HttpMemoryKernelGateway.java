package cn.tolim.righthand.agent;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.ApiPaths;
import cn.tolim.righthand.communal.web.InternalAuth;
import cn.tolim.righthand.communal.web.RequestContextHolder;
import cn.tolim.righthand.communal.web.TraceHeaders;
import cn.tolim.righthand.domain.memory.MemoryKernelGateway;
import cn.tolim.righthand.agent.dto.KernelRecallRequestDto;
import cn.tolim.righthand.agent.dto.KernelRecallResponseDto;
import cn.tolim.righthand.agent.dto.KernelRememberRequestDto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;

public final class HttpMemoryKernelGateway implements MemoryKernelGateway {

    private static final String RECALL_PATH = ApiPaths.PREFIX + "/kernel/recall";
    private static final String REMEMBER_PATH = ApiPaths.PREFIX + "/kernel/remember";
    private static final String NO_RESPONSE = "no response";

    private final RestClient restClient;
    private final ObjectMapper mapper;
    private final String recallUri;
    private final String rememberUri;
    private final String internalToken;

    public HttpMemoryKernelGateway(RestClient restClient, String baseUrl, String internalToken) {
        this.restClient = Validate.notNull(restClient, "restClient");
        this.mapper = new ObjectMapper();
        String normalized = Validate.notBlank(baseUrl, "baseUrl");
        if (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        this.recallUri = normalized + RECALL_PATH;
        this.rememberUri = normalized + REMEMBER_PATH;
        this.internalToken = internalToken == null ? "" : internalToken.strip();
    }

    @Override
    public String recall(String sessionId, String prompt) {
        KernelRecallRequestDto request = new KernelRecallRequestDto(
                Validate.notBlank(sessionId, "sessionId"),
                Validate.notBlank(prompt, "prompt"));
        RawResponse response = post(recallUri, request);
        if (response.status() != HttpStatus.OK.value()) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, response.status());
        }
        KernelRecallResponseDto body = readRecall(response.body());
        if (body.prompt() == null || body.prompt().isBlank()) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, "prompt");
        }
        return body.prompt();
    }

    @Override
    public void remember(String sessionId, String userText, String assistantText) {
        KernelRememberRequestDto request = new KernelRememberRequestDto(
                Validate.notBlank(sessionId, "sessionId"),
                Validate.notBlank(userText, "userText"),
                Validate.notBlank(assistantText, "assistantText"));
        RawResponse response = post(rememberUri, request);
        if (response.status() != HttpStatus.NO_CONTENT.value()) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, response.status());
        }
    }

    private RawResponse post(String uri, Object request) {
        String body = writeRequest(request);
        try {
            RestClient.RequestBodySpec spec = restClient.post().uri(uri);
            if (!internalToken.isEmpty()) {
                spec.header(InternalAuth.TOKEN_HEADER, internalToken);
            }
            RequestContextHolder.currentOrEmpty()
                    .ifPresent(context -> spec.header(TraceHeaders.TRACE_ID, context.traceId()));
            return spec
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((httpRequest, response) -> new RawResponse(response.getStatusCode().value(),
                            StreamUtils.copyToString(response.getBody(), StandardCharsets.UTF_8)));
        } catch (RestClientException exception) {
            throw new BizException(AgentErrorCode.REQUEST_FAILED, exception, NO_RESPONSE);
        }
    }

    private String writeRequest(Object request) {
        try {
            return mapper.writeValueAsString(request);
        } catch (JsonProcessingException exception) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, exception, "request");
        }
    }

    private KernelRecallResponseDto readRecall(String body) {
        try {
            return mapper.readValue(body, KernelRecallResponseDto.class);
        } catch (JsonProcessingException exception) {
            throw new BizException(AgentErrorCode.INVALID_RESPONSE, exception, "response");
        }
    }

    private record RawResponse(int status, String body) {
    }
}
