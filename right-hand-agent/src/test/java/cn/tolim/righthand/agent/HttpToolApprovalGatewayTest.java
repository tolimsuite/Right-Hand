package cn.tolim.righthand.agent;

import cn.tolim.righthand.agent.dto.ToolApprovalViewDto;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.InternalAuth;
import cn.tolim.righthand.communal.web.RequestContext;
import cn.tolim.righthand.communal.web.RequestContextHolder;
import cn.tolim.righthand.communal.web.TraceHeaders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpToolApprovalGatewayTest {

    private static final String BASE_URL = "http://agent.test";
    private static final String TOKEN = "internal-secret";
    private static final String TASK_ID = "11111111-1111-4111-8111-111111111111";
    private static final String APPROVAL_TOKEN = "approval-token-1";
    private static final String DECISION_URL = BASE_URL + "/apis/right-hand.tolim.cn/v1/runs/" + TASK_ID
            + "/tool-approvals/" + APPROVAL_TOKEN;

    private MockRestServiceServer server;
    private HttpToolApprovalGateway gateway;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        gateway = new HttpToolApprovalGateway(builder.build(), BASE_URL, TOKEN);
    }

    @Test
    void approvesTheToolCallAndParsesTheView() {
        server.expect(requestTo(DECISION_URL + "/approve"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(InternalAuth.TOKEN_HEADER, TOKEN))
                .andRespond(withSuccess(view("APPROVED"), MediaType.APPLICATION_JSON));

        ToolApprovalViewDto view = gateway.approve(Id.of(TASK_ID), APPROVAL_TOKEN);

        assertEquals(TASK_ID, view.taskId());
        assertEquals(APPROVAL_TOKEN, view.token());
        assertEquals("probe", view.tool());
        assertEquals("APPROVED", view.status());
        assertEquals("2026-12-11T00:01:00Z", view.decidedAt());
        server.verify();
    }

    @Test
    void rejectsTheToolCall() {
        server.expect(requestTo(DECISION_URL + "/reject"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(InternalAuth.TOKEN_HEADER, TOKEN))
                .andRespond(withSuccess(view("REJECTED"), MediaType.APPLICATION_JSON));

        ToolApprovalViewDto view = gateway.reject(Id.of(TASK_ID), APPROVAL_TOKEN);

        assertEquals("REJECTED", view.status());
        server.verify();
    }

    @Test
    void propagatesTheTraceIdHeaderFromTheRequestContext() {
        RequestContextHolder.open(RequestContext.of("trace-1"));
        try {
            server.expect(requestTo(DECISION_URL + "/approve"))
                    .andExpect(header(TraceHeaders.TRACE_ID, "trace-1"))
                    .andRespond(withSuccess(view("APPROVED"), MediaType.APPLICATION_JSON));

            gateway.approve(Id.of(TASK_ID), APPROVAL_TOKEN);

            server.verify();
        } finally {
            RequestContextHolder.clear();
        }
    }

    @Test
    void mapsAnUnknownApprovalToNotFound() {
        server.expect(requestTo(DECISION_URL + "/approve"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        BizException exception = assertThrows(BizException.class,
                () -> gateway.approve(Id.of(TASK_ID), APPROVAL_TOKEN));

        assertEquals(AgentErrorCode.TOOL_APPROVAL_NOT_FOUND, exception.errorCode());
        assertEquals(List.of(TASK_ID, APPROVAL_TOKEN), exception.arguments());
        assertNull(exception.getCause());
        server.verify();
    }

    @Test
    void mapsADecidedApprovalToConflict() {
        server.expect(requestTo(DECISION_URL + "/reject"))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        BizException exception = assertThrows(BizException.class,
                () -> gateway.reject(Id.of(TASK_ID), APPROVAL_TOKEN));

        assertEquals(AgentErrorCode.TOOL_APPROVAL_DECIDED, exception.errorCode());
        assertEquals(List.of(TASK_ID, APPROVAL_TOKEN), exception.arguments());
        server.verify();
    }

    @Test
    void mapsAnUnhandledStatusToRequestFailed() {
        server.expect(requestTo(DECISION_URL + "/approve"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        BizException exception = assertThrows(BizException.class,
                () -> gateway.approve(Id.of(TASK_ID), APPROVAL_TOKEN));

        assertEquals(AgentErrorCode.REQUEST_FAILED, exception.errorCode());
        assertEquals(List.of(500), exception.arguments());
        server.verify();
    }

    @Test
    void wrapsTransportFailureAsRequestFailedWithCause() {
        HttpToolApprovalGateway unavailable = new HttpToolApprovalGateway(RestClient.builder()
                .requestFactory((uri, requestMethod) -> {
                    throw new IOException("connection refused");
                })
                .build(), BASE_URL, TOKEN);

        BizException exception = assertThrows(BizException.class,
                () -> unavailable.approve(Id.of(TASK_ID), APPROVAL_TOKEN));

        assertEquals(AgentErrorCode.REQUEST_FAILED, exception.errorCode());
        assertInstanceOf(RestClientException.class, exception.getCause());
        assertInstanceOf(IOException.class, exception.getCause().getCause());
    }

    @Test
    void rejectsAMalformedView() {
        server.expect(requestTo(DECISION_URL + "/approve"))
                .andRespond(withSuccess("not-json", MediaType.APPLICATION_JSON));

        BizException exception = assertThrows(BizException.class,
                () -> gateway.approve(Id.of(TASK_ID), APPROVAL_TOKEN));

        assertEquals(AgentErrorCode.INVALID_RESPONSE, exception.errorCode());
        assertEquals(List.of("response"), exception.arguments());
        server.verify();
    }

    @Test
    void rejectsAViewForAnotherApprovalToken() {
        server.expect(requestTo(DECISION_URL + "/approve"))
                .andRespond(withSuccess(view("APPROVED").replace(APPROVAL_TOKEN, "another-token"),
                        MediaType.APPLICATION_JSON));

        BizException exception = assertThrows(BizException.class,
                () -> gateway.approve(Id.of(TASK_ID), APPROVAL_TOKEN));

        assertEquals(AgentErrorCode.INVALID_RESPONSE, exception.errorCode());
        server.verify();
    }

    @Test
    void rejectsAViewWithAnUnknownStatus() {
        server.expect(requestTo(DECISION_URL + "/approve"))
                .andRespond(withSuccess(view("DRAFT"), MediaType.APPLICATION_JSON));

        BizException exception = assertThrows(BizException.class,
                () -> gateway.approve(Id.of(TASK_ID), APPROVAL_TOKEN));

        assertEquals(AgentErrorCode.INVALID_RESPONSE, exception.errorCode());
        server.verify();
    }

    @Test
    void rejectsABlankApprovalToken() {
        BizException exception = assertThrows(BizException.class,
                () -> gateway.approve(Id.of(TASK_ID), " "));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of("token"), exception.arguments());
    }

    @Test
    void rejectsATokenThatCannotFormAPathSegment() {
        BizException exception = assertThrows(BizException.class,
                () -> gateway.approve(Id.of(TASK_ID), "../escape"));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        assertEquals(List.of("token"), exception.arguments());
    }

    private static String view(String status) {
        return """
                {
                  "taskId": "11111111-1111-4111-8111-111111111111",
                  "token": "approval-token-1",
                  "tool": "probe",
                  "argumentsDigest": "%s",
                  "status": "%s",
                  "createdAt": "2026-12-11T00:00:00Z",
                  "decidedAt": "2026-12-11T00:01:00Z"
                }
                """.formatted("d".repeat(64), status);
    }
}
