package cn.tolim.righthand.communal.text;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogSanitizerTest {

    @Test
    void masksBearerTokensAndApiKeys() {
        String sanitized = LogSanitizer.sanitize(
                "call with Authorization: Bearer abcdefgh123456 and key sk-abcdefgh123456");
        assertFalse(sanitized.contains("abcdefgh123456"));
        assertTrue(sanitized.contains("Bearer ***"));
        assertTrue(sanitized.contains("sk-***"));
    }

    @Test
    void masksNamedSecrets() {
        assertEquals("apiKey=***", LogSanitizer.sanitize("apiKey=SECRETVALUE"));
        assertEquals("token=***", LogSanitizer.sanitize("token=SECRETVALUE"));
    }

    @Test
    void leavesBenignMessagesUntouched() {
        assertEquals("task SUCCEEDED", LogSanitizer.sanitize("task SUCCEEDED"));
    }
}
