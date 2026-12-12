package cn.tolim.righthand.agent;

import cn.tolim.righthand.communal.error.BizException;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpMemoryKernelGatewayTest {

    private static final String BASE_URL = "http://agent.test";
    private static final String TOKEN = "internal-secret";
    private static final String SESSION_ID = "11111111-1111-4111-8111-111111111111";

    private MockRestServiceServer server;
    private HttpMemoryKernelGateway gateway;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        gateway = new HttpMemoryKernelGateway(builder.build(), BASE_URL, TOKEN);
    }

    @Test
    void postsRecallAndReturnsTheAssembledPrompt() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/kernel/recall"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(InternalAuth.TOKEN_HEADER, TOKEN))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"sessionId": "11111111-1111-4111-8111-111111111111", "prompt": "a red fox"}
                        """))
                .andRespond(withSuccess("""
                        {
                          "sessionId": "11111111-1111-4111-8111-111111111111",
                          "recalled": "<recalled-memory>- warm gradients</recalled-memory>",
                          "persistent": "persona",
                          "prompt": "# Persistent memory\\npersona\\n\\n# Request\\na red fox"
                        }
                        """, MediaType.APPLICATION_JSON));

        String prompt = gateway.recall(SESSION_ID, "a red fox");

        assertEquals("# Persistent memory\npersona\n\n# Request\na red fox", prompt);
        server.verify();
    }

    @Test
    void propagatesTheTraceIdHeaderFromTheRequestContext() {
        RequestContextHolder.open(RequestContext.of("trace-1"));
        try {
            server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/kernel/recall"))
                    .andExpect(header(TraceHeaders.TRACE_ID, "trace-1"))
                    .andRespond(withSuccess("""
                            {"sessionId": "s1", "prompt": "p"}
                            """, MediaType.APPLICATION_JSON));

            gateway.recall("s1", "a red fox");

            server.verify();
        } finally {
            RequestContextHolder.clear();
        }
    }

    @Test
    void postsRememberAndAcceptsNoContent() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/kernel/remember"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(InternalAuth.TOKEN_HEADER, TOKEN))
                .andExpect(content().json("""
                        {
                          "sessionId": "11111111-1111-4111-8111-111111111111",
                          "userText": "a red fox",
                          "assistantText": "image/png https://cdn.example/a.png"
                        }
                        """))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));

        gateway.remember(SESSION_ID, "a red fox", "image/png https://cdn.example/a.png");

        server.verify();
    }

    @Test
    void rejectsAnUnexpectedStatus() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/kernel/recall"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        BizException exception = assertThrows(BizException.class,
                () -> gateway.recall(SESSION_ID, "a red fox"));

        assertEquals(AgentErrorCode.REQUEST_FAILED, exception.errorCode());
        server.verify();
    }

    @Test
    void rejectsAResponseWithoutAPrompt() {
        server.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/kernel/recall"))
                .andRespond(withSuccess("""
                        {"sessionId": "s1", "recalled": "", "persistent": ""}
                        """, MediaType.APPLICATION_JSON));

        BizException exception = assertThrows(BizException.class, () -> gateway.recall("s1", "a red fox"));

        assertEquals(AgentErrorCode.INVALID_RESPONSE, exception.errorCode());
        server.verify();
    }

    @Test
    void omitsTheTokenHeaderWhenNoInternalTokenIsConfigured() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer anonymousServer = MockRestServiceServer.bindTo(builder).build();
        HttpMemoryKernelGateway anonymousGateway = new HttpMemoryKernelGateway(builder.build(), BASE_URL, " ");
        anonymousServer.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/kernel/recall"))
                .andExpect(request -> assertNull(request.getHeaders().getFirst(InternalAuth.TOKEN_HEADER)))
                .andRespond(withSuccess("""
                        {"sessionId": "s1", "recalled": "", "persistent": "", "prompt": "p"}
                        """, MediaType.APPLICATION_JSON));

        assertEquals("p", anonymousGateway.recall("s1", "a red fox"));
        anonymousServer.verify();
    }

    @Test
    void normalizesTrailingSlashInBaseUrl() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer trailingSlashServer = MockRestServiceServer.bindTo(builder).build();
        HttpMemoryKernelGateway trailingSlashGateway = new HttpMemoryKernelGateway(builder.build(), BASE_URL + "/", TOKEN);
        trailingSlashServer.expect(requestTo(BASE_URL + "/apis/right-hand.tolim.cn/v1/kernel/recall"))
                .andRespond(withSuccess("""
                        {"sessionId": "s1", "recalled": "", "persistent": "", "prompt": "p"}
                        """, MediaType.APPLICATION_JSON));

        assertEquals("p", trailingSlashGateway.recall("s1", "a red fox"));
        trailingSlashServer.verify();
    }
}
