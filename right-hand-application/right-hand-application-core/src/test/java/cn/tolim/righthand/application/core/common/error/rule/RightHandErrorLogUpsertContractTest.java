package cn.tolim.righthand.application.core.common.error.rule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import cn.tolim.righthand.application.core.platform.mapper.RightHandErrorLogMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RightHandErrorLogUpsertContractTest {
    @Test
    void repeatedFailureMessagesReuseSampleHashForUpsert() {
        RightHandErrorLogMapper mapper = mock(RightHandErrorLogMapper.class);
        RightHandErrorLogService service = new RightHandErrorLogService(mapper);
        String raw = "provider invocation failed at 2026-12-25T12:00:00Z";

        service.recordMiss("kling", "canvas-video-model", "11", -1, raw, "UPSTREAM_SERVER_ERROR");
        service.recordMiss("kling", "canvas-video-model", "12", -1, raw, "UPSTREAM_SERVER_ERROR");

        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(mapper, times(2))
                .upsertSample(
                        eq("kling"),
                        eq("canvas-video-model"),
                        isNull(),
                        eq(raw),
                        isNull(),
                        eq("UPSTREAM_SERVER_ERROR"),
                        hash.capture(),
                        anyString());
        List<String> hashes = hash.getAllValues();
        assertEquals(2, hashes.size());
        assertNotNull(hashes.get(0));
        assertTrue(hashes.get(0).matches("[0-9a-f]{32}"));
        assertEquals(hashes.get(0), hashes.get(1));
    }

    @Test
    void mapperConflictTargetMatchesFormalUniqueIndexMigration() throws IOException {
        String xml;
        try (var stream = getClass().getResourceAsStream("/mapper/right-hand/RightHandErrorLogMapper.xml")) {
            assertNotNull(stream);
            xml = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(xml.contains("ON CONFLICT (sample_hash) DO UPDATE SET"));
        assertTrue(xml.contains("occurrence_count   = right_hand_error_log.occurrence_count + 1"));
        assertFalse(xml.contains("occurrence_count   = occurrence_count + 1"));

        Path migration = migrationPath();
        String sql = Files.readString(migration, StandardCharsets.UTF_8);
        assertTrue(sql.contains("GROUP BY sample_hash"));
        assertTrue(sql.contains("HAVING count(*) > 1"));
        assertTrue(sql.contains("CREATE UNIQUE INDEX CONCURRENTLY IF NOT EXISTS uk_right_hand_error_log_sample_hash"));
        assertTrue(sql.contains("ON right_hand_error_log (sample_hash)"));
    }

    private static Path migrationPath() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path candidate = current.resolve("deploy/sql/2026-12-25-right-hand-error-log-sample-hash-unique.sql");
            if (Files.isRegularFile(candidate)) return candidate;
            current = current.getParent();
        }
        throw new IllegalStateException("migration not found");
    }
}
