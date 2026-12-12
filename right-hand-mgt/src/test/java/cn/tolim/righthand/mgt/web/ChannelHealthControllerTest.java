package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.domain.channel.ChannelInvocation;
import cn.tolim.righthand.domain.channel.ChannelInvocationRepository;
import cn.tolim.righthand.domain.channel.ChannelInvocationSummary;
import cn.tolim.righthand.domain.channel.ChannelInvocationUsage;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChannelHealthControllerTest {

    private static final String CHANNELS = "/apis/right-hand.tolim.cn/v1/channels";
    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Instant LAST_SUCCESS = Instant.parse("2026-12-11T23:00:00Z");

    private final StubChannelInvocationRepository invocations = new StubChannelInvocationRepository();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ChannelHealthController(invocations, Clock.fixed(NOW, ZoneOffset.UTC)))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void healthDefaultsToTheLastDay() throws Exception {
        mockMvc.perform(get(CHANNELS + "/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.windowHours").value(24))
                .andExpect(jsonPath("$.since").value("2026-12-11T00:00:00Z"))
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.hasNext").value(false));

        assertEquals(NOW.minusSeconds(86_400), invocations.since);
    }

    @Test
    void healthClampsTheWindowAtAWeek() throws Exception {
        mockMvc.perform(get(CHANNELS + "/health").param("hours", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.windowHours").value(168))
                .andExpect(jsonPath("$.since").value("2026-12-05T00:00:00Z"));

        assertEquals(NOW.minusSeconds(168 * 3_600), invocations.since);
    }

    @Test
    void healthRejectsANonPositiveOrNonNumericWindow() throws Exception {
        mockMvc.perform(get(CHANNELS + "/health").param("hours", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
        mockMvc.perform(get(CHANNELS + "/health").param("hours", "day"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void healthReportsEachModelAggregate() throws Exception {
        invocations.channelRows = List.of(new ChannelInvocationSummary("openai", "gpt-image-1", 4, 3, 1, 250L,
                LAST_SUCCESS, null));

        mockMvc.perform(get(CHANNELS + "/health").param("hours", "48"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.windowHours").value(48))
                .andExpect(jsonPath("$.items[0].channelName").value("openai"))
                .andExpect(jsonPath("$.items[0].modelId").value("gpt-image-1"))
                .andExpect(jsonPath("$.items[0].invocations").value(4))
                .andExpect(jsonPath("$.items[0].successes").value(3))
                .andExpect(jsonPath("$.items[0].failures").value(1))
                .andExpect(jsonPath("$.items[0].successRate").value(0.75))
                .andExpect(jsonPath("$.items[0].averageLatencyMs").value(250))
                .andExpect(jsonPath("$.items[0].lastSuccessAt").value("2026-12-11T23:00:00Z"))
                .andExpect(jsonPath("$.items[0].lastFailureAt").doesNotExist());
    }

    @Test
    void healthPaginatesTheSortedRows() throws Exception {
        invocations.channelRows = List.of(
                new ChannelInvocationSummary("flux", "gpt-image-2", 1, 1, 0, 100L, LAST_SUCCESS, null),
                new ChannelInvocationSummary("openai", "gpt-image-1", 2, 1, 1, 200L, LAST_SUCCESS, LAST_SUCCESS),
                new ChannelInvocationSummary("openai", "veo-1", 1, 0, 1, 300L, null, LAST_SUCCESS));

        mockMvc.perform(get(CHANNELS + "/health").param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].channelName").value("flux"))
                .andExpect(jsonPath("$.items[1].modelId").value("gpt-image-1"))
                .andExpect(jsonPath("$.hasNext").value(true));

        mockMvc.perform(get(CHANNELS + "/health").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].modelId").value("veo-1"))
                .andExpect(jsonPath("$.hasNext").value(false));

        mockMvc.perform(get(CHANNELS + "/health").param("page", "2").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void healthRejectsAnOversizedPage() throws Exception {
        mockMvc.perform(get(CHANNELS + "/health").param("size", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void usageAggregatesEachChannelCapabilityForTheWindow() throws Exception {
        invocations.usageRows = List.of(
                new ChannelInvocationUsage("openai", ChannelCapability.IMAGE, 3, 2, 1, 120L),
                new ChannelInvocationUsage("openai", ChannelCapability.VIDEO, 1, 1, 0, 900L));

        mockMvc.perform(get(CHANNELS + "/usage").param("hours", "48"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.windowHours").value(48))
                .andExpect(jsonPath("$.since").value("2026-12-10T00:00:00Z"))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].channelName").value("openai"))
                .andExpect(jsonPath("$.items[0].capability").value("image"))
                .andExpect(jsonPath("$.items[0].invocations").value(3))
                .andExpect(jsonPath("$.items[0].successes").value(2))
                .andExpect(jsonPath("$.items[0].failures").value(1))
                .andExpect(jsonPath("$.items[0].averageLatencyMs").value(120))
                .andExpect(jsonPath("$.items[1].capability").value("video"))
                .andExpect(jsonPath("$.hasNext").value(false));

        assertEquals(NOW.minusSeconds(48 * 3_600), invocations.since);
    }

    @Test
    void usageReturnsAnEmptyPageWithoutInvocations() throws Exception {
        mockMvc.perform(get(CHANNELS + "/usage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(0));
    }

    private static final class StubChannelInvocationRepository implements ChannelInvocationRepository {

        private List<ChannelInvocationSummary> channelRows = List.of();
        private List<ChannelInvocationUsage> usageRows = List.of();
        private Instant since;

        @Override
        public void record(ChannelInvocation invocation) {
            throw new AssertionError("record must not be called");
        }

        @Override
        public List<ChannelInvocationSummary> channelSummary(Instant since) {
            this.since = since;
            return channelRows;
        }

        @Override
        public List<ChannelInvocationUsage> capabilityUsage(Instant since) {
            this.since = since;
            return usageRows;
        }
    }
}
