package cn.tolim.righthand.plugin.llm;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LlmChannelAssemblyTest {

    private static LlmModelConfig config(String channelName, String modelId, String baseUrl, String ciphertext) {
        return new LlmModelConfig(channelName, modelId, baseUrl, ciphertext);
    }

    @Test
    void assemblesChannelsAndResolvesSecrets() {
        AtomicReference<String> seenCiphertext = new AtomicReference<>();
        Map<String, LlmChatClient> clients = LlmChannelAssembly.assembleByChannelName(List.of(
                        config("openai", "chat-1", "http://localhost:1/v1", "cipher-1"),
                        config("openai", "chat-2", "http://localhost:1/v1", "cipher-2")),
                ciphertext -> {
                    seenCiphertext.set(ciphertext);
                    return "key-" + ciphertext;
                });
        assertEquals(1, clients.size());
        assertInstanceOf(LangChain4jLlmChatClient.class, clients.get("openai"));
        assertEquals("cipher-2", seenCiphertext.get());
    }

    @Test
    void returnsEmptyMapWithoutConfigs() {
        assertTrue(LlmChannelAssembly.assembleByChannelName(List.of(), ciphertext -> "key").isEmpty());
    }

    @Test
    void rejectsIncompleteConfiguration() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> LlmChannelAssembly.assembleByChannelName(List.of(
                        config("openai", "chat-1", " ", "cipher-1")),
                        ciphertext -> "key")).errorCode());
        assertThrows(BizException.class, () -> LlmChannelAssembly.assembleByChannelName(List.of(
                config("openai", "chat-1", "http://localhost:1/v1", null)),
                ciphertext -> "key"));
        assertThrows(BizException.class, () -> LlmChannelAssembly.assembleByChannelName(List.of(
                config("openai", "chat-1", "http://localhost:1/v1", "cipher-1")),
                ciphertext -> " "));
        assertThrows(BizException.class, () -> new LlmModelConfig(" ", "chat-1", "http://x", "c"));
    }
}
