package com.righthand.realtime.service.hub;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

class RealtimeSignalTest {
    @Test
    void rejectsBlankChannel() {
        assertThatThrownBy(() -> new RealtimeSignal(" ", 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("channel");
    }

    @Test
    void rejectsNonPositiveSequence() {
        assertThatThrownBy(() -> new RealtimeSignal("workspace:1", 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("seq");
    }
}
