package com.righthand.realtime.service.presence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class RealtimePresenceServiceTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void rejectsInvalidConfigurationAndIdentifiers() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

        assertThatThrownBy(() -> new RealtimePresenceService(jdbcTemplate, CLOCK, 0, ""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("right-hand.realtime.presence-ttl-ms");
        RealtimePresenceService service = new RealtimePresenceService(jdbcTemplate, CLOCK, 30_000, "");
        assertThatThrownBy(() -> service.register(" ", "workspace:1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("connectionId");
        assertThatThrownBy(() -> service.register("connection-1", ""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("channel");
        assertThatThrownBy(() -> service.register("c".repeat(129), "workspace:1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("128");
        assertThatThrownBy(() -> service.heartbeat("", "workspace:1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("connectionId");
        assertThatThrownBy(() -> service.remove(" "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("connectionId");
        assertThatThrownBy(() -> service.activeConnections(" "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("channel");
    }

    @Test
    void derivesNonBlankInstanceIdOrUsesConfiguredValue() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

        RealtimePresenceService generated = new RealtimePresenceService(jdbcTemplate, CLOCK, 30_000, "");
        RealtimePresenceService configured =
                new RealtimePresenceService(jdbcTemplate, CLOCK, 30_000, "  instance-a  ");

        assertThat(generated.instanceId()).isNotBlank();
        assertThat(configured.instanceId()).isEqualTo("instance-a");
        assertThatThrownBy(() -> new RealtimePresenceService(jdbcTemplate, CLOCK, 30_000, " ".repeat(1) + "i".repeat(129)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("instance-id");
    }
}
