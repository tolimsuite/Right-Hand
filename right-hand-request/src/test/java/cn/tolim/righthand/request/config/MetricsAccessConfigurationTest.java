package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.web.InternalAuth;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetricsAccessConfigurationTest {

    private static final String TOKEN = "internal-secret";

    private final MetricsAccessConfiguration configuration = new MetricsAccessConfiguration();

    @Test
    void rejectsAScrapeWithoutTheInternalToken() throws Exception {
        MockHttpServletResponse response = dispatch(filter(TOKEN), prometheus(), null);

        assertEquals(401, response.getStatus());
    }

    @Test
    void acceptsTheInternalTokenHeader() throws Exception {
        DispatchResult result = dispatchWithChain(filter(TOKEN), prometheus(), TOKEN, null);

        assertEquals(200, result.response().getStatus());
        assertTrue(result.chainInvoked());
    }

    @Test
    void acceptsABearerAuthorizationHeader() throws Exception {
        DispatchResult result = dispatchWithChain(filter(TOKEN), prometheus(), null, "Bearer " + TOKEN);

        assertTrue(result.chainInvoked());
    }

    @Test
    void rejectsAMismatchedToken() throws Exception {
        MockHttpServletResponse response = dispatch(filter(TOKEN), prometheus(), "other-secret");

        assertEquals(401, response.getStatus());
    }

    @Test
    void rejectsEveryScrapeWhenTheInternalTokenIsNotConfigured() throws Exception {
        MockHttpServletResponse response = dispatch(filter(" "), prometheus(), "any");

        assertEquals(401, response.getStatus());
    }

    private MetricsAccessConfiguration.TokenGatedPrometheusFilter filter(String token) {
        return configuration.prometheusTokenFilter(token).getFilter();
    }

    private static MockHttpServletResponse dispatch(MetricsAccessConfiguration.TokenGatedPrometheusFilter filter,
                                                    MockHttpServletRequest request, String tokenHeader)
            throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        if (tokenHeader != null) {
            request.addHeader(InternalAuth.TOKEN_HEADER, tokenHeader);
        }
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    private static DispatchResult dispatchWithChain(MetricsAccessConfiguration.TokenGatedPrometheusFilter filter,
                                                    MockHttpServletRequest request, String tokenHeader,
                                                    String authorization) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        if (tokenHeader != null) {
            request.addHeader(InternalAuth.TOKEN_HEADER, tokenHeader);
        }
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        boolean[] invoked = new boolean[1];
        filter.doFilter(request, response, new MockFilterChain(new jakarta.servlet.http.HttpServlet() {
            @Override
            protected void service(jakarta.servlet.http.HttpServletRequest req,
                                   jakarta.servlet.http.HttpServletResponse res) {
                res.setStatus(200);
                invoked[0] = true;
            }
        }));
        return new DispatchResult(response, invoked[0]);
    }

    private static MockHttpServletRequest prometheus() {
        return new MockHttpServletRequest("GET", "/actuator/prometheus");
    }

    private record DispatchResult(MockHttpServletResponse response, boolean chainInvoked) {
    }
}
