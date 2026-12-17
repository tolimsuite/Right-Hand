package com.righthand.realtime.service.hub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

class RealtimeChannelsTest {
    @Test
    void buildsChannelKeysFromResourceIds() {
        assertThat(RealtimeChannels.imageGeneration(42)).isEqualTo("image-generation:42");
        assertThat(RealtimeChannels.workspace(7)).isEqualTo("workspace:7");
    }

    @Test
    void rejectsNonPositiveResourceIds() {
        assertThatThrownBy(() -> RealtimeChannels.imageGeneration(0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("taskId");
        assertThatThrownBy(() -> RealtimeChannels.workspace(-1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("workspaceId");
    }
}
