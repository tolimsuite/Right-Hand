package com.righthand.server;

import static org.assertj.core.api.Assertions.assertThat;

import com.righthand.support.ApiPaths;
import com.righthand.support.Version;
import org.junit.jupiter.api.Test;

class ApiPathsTest {
    @Test
    void exposesTheBrainIdStyleVersionedPrefix() {
        assertThat(Version.VERSION).isNotBlank();
        assertThat(ApiPaths.API_PATH).isEqualTo("/apis/right-hand.tolim.cn/" + Version.VERSION);
        assertThat(ApiPaths.API_PATH).doesNotStartWith("/api/");
        assertThat(ApiPaths.API_PATH).doesNotEndWith("/");
    }
}
