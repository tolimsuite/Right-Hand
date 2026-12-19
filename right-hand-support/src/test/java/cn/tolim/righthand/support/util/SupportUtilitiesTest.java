package cn.tolim.righthand.support.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class SupportUtilitiesTest {

    @Test
    void arithUsesDecimalHalfUpSemantics() {
        assertEquals(0.3, Arith.add(0.1, 0.2));
        assertEquals(0.1, Arith.sub(0.3, 0.2));
        assertEquals(0.03, Arith.mul(0.1, 0.3));
        assertEquals(0.33333, Arith.div(1, 3, 5));
        assertEquals(0.3333333333, Arith.div(1, 3));
        assertEquals(1.23, Arith.round(1.23456, 2));
        assertEquals(0.0, Arith.div(0, 3));
        assertThrows(IllegalArgumentException.class, () -> Arith.div(1, 2, -1));
        assertThrows(IllegalArgumentException.class, () -> Arith.round(1.2, -1));
    }

    @Test
    void logSanitizerMasksSensitiveValues() {
        assertEquals("*****6", LogSanitizer.maskCode("123456"));
        assertEquals("******", LogSanitizer.maskCode("1234567").substring(0, 6));
        assertEquals("*", LogSanitizer.maskCode("1"));
        assertNull(LogSanitizer.maskCode(null));
        assertEquals("138****5678", LogSanitizer.maskPhone("13812345678"));
        assertEquals("123", LogSanitizer.maskPhone("123"));
        assertEquals("a****@example.com", LogSanitizer.maskEmail("alice@example.com"));
        assertNull(LogSanitizer.maskEmail(null));
        assertEquals("110***********1234", LogSanitizer.maskIdCard("110101199001011234"));
        assertEquals("张**", LogSanitizer.maskName("张三丰"));
        assertEquals("*", LogSanitizer.maskName("张"));
        assertEquals("1234**7890", LogSanitizer.maskSecret("1234567890"));
        assertEquals("********", LogSanitizer.maskSecret("12345678"));
        assertEquals("*234567", LogSanitizer.maskOpenId("1234567"));
        assertEquals(
                "https://x.test/?access_token=***&page=2&sign=***",
                LogSanitizer.maskUrl("https://x.test/?access_token=abc&page=2&sign=xyz"));
        assertEquals("https://x.test/plain", LogSanitizer.maskUrl("https://x.test/plain"));
    }

    @Test
    void userFacingMessagesAreSafeAndLocalized() {
        assertTrue(UserFacingErrorMessage.isIntegerTimestampError("提示词时间戳须为整数秒"));
        assertTrue(
                UserFacingErrorMessage.isIntegerTimestampError("  timestamp instructions must use integer seconds  "));
        assertFalse(UserFacingErrorMessage.isIntegerTimestampError("other"));
        assertEquals(
                "提示词时间戳须为整数秒",
                UserFacingErrorMessage.localize("timestamp instructions must use integer seconds", null));
        assertEquals("中文业务提示", UserFacingErrorMessage.localize("中文业务提示", "fallback"));
        assertEquals("回退文案", UserFacingErrorMessage.localize("english", "回退文案"));
        assertEquals("操作失败，请稍后重试", UserFacingErrorMessage.localize(null, null));
    }

    @Test
    void identifiersAreUniqueAndWellFormed() {
        String uuid = IdUtils.randomUUID();
        assertEquals(36, uuid.length());
        assertEquals(uuid, UUID.fromString(uuid).toString());
        assertEquals(32, IdUtils.simpleUUID().length());
        assertEquals(32, IdUtils.fastSimpleUUID().length());
        assertNotEquals(uuid, IdUtils.randomUUID());
        assertTrue(IdUtils.getRandomNum(8).matches("[0-9]{8}"));
        UUID parsed = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
        assertEquals(1, parsed.version());
        assertEquals("123e4567e89b12d3a456426614174000", parsed.toString(true));
        assertEquals(4, UUID.randomUUID().version());
        assertNotEquals(UUID.randomUUID(), UUID.randomUUID());
    }

    @Test
    void base64AndMd5WorkOnUtf8Bytes() {
        byte[] bytes = "right-hand-你好".getBytes(StandardCharsets.UTF_8);
        String encoded = Base64.encode(bytes);
        assertEquals("right-hand-你好", new String(Base64.decode(encoded), StandardCharsets.UTF_8));
        assertEquals("", Base64.encode(new byte[0]));
        assertEquals(0, Base64.decode("").length);
        assertEquals("0192023a7bbd73250516f069df18b500", Md5Utils.hash("admin123"));
        assertEquals(32, Md5Utils.hash("anything").length());
    }

    @Test
    void threadsShutsDownExecutorAndCustomUuidRejectsBadInput() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        assertTrue(executor.submit(() -> 1).get(2, TimeUnit.SECONDS) == 1);
        Threads.shutdownAndAwaitTermination(executor);
        assertTrue(executor.isTerminated());
        assertThrows(IllegalArgumentException.class, () -> UUID.fromString("not-a-uuid"));
    }
}
