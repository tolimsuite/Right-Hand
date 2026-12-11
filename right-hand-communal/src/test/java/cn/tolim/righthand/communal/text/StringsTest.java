package cn.tolim.righthand.communal.text;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StringsTest {

    @Test
    void masksPhoneNumbers() {
        assertEquals("138****5678", Strings.maskPhone("13812345678"));
        assertEquals("***", Strings.maskPhone("123"));
    }

    @Test
    void masksApiKeys() {
        assertEquals("sk-a*****gh", Strings.maskApiKey("sk-abcdefgh"));
        assertEquals("******", Strings.maskApiKey("short1"));
    }

    @Test
    void truncatesWithEllipsis() {
        assertEquals("abcdef", Strings.truncate("abcdef", 6));
        assertEquals("abc...", Strings.truncate("abcdefgh", 6));
        assertTrue(Strings.truncate("abcdefgh", 6).startsWith("abc"));
        assertThrows(BizException.class, () -> Strings.truncate("abcdefgh", 3));
    }

    @Test
    void convertsCamelCaseToSnakeCase() {
        assertEquals("task_status", Strings.toSnakeCase("TaskStatus"));
        assertEquals("channel_capability", Strings.toSnakeCase("ChannelCapability"));
        assertEquals("code", Strings.toSnakeCase("Code"));
    }
}
