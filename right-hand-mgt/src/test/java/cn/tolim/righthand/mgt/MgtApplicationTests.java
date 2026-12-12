package cn.tolim.righthand.mgt;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {"spring.flyway.enabled=false", "right-hand.worker.enabled=false",
        "spring.session.data.redis.repository-type=default"})
class MgtApplicationTests {

    @DynamicPropertySource
    static void fakeFfmpeg(DynamicPropertyRegistry registry) throws IOException {
        Path fake = Files.createTempFile("ffmpeg", ".sh");
        Files.writeString(fake, "#!/bin/sh\nexit 0\n", StandardCharsets.UTF_8);
        assertTrue(fake.toFile().setExecutable(true));
        registry.add("right-hand.media.ffmpeg-path", fake::toString);
    }

    @Test
    void contextLoads() {
    }
}
