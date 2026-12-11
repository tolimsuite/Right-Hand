package cn.tolim.righthand.plugin.llm;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.plugin.PluginErrorCode;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LangChain4jLlmChatClientTest {

    @Test
    void mapsChatResponseToResult() {
        AtomicReference<ChatRequest> seen = new AtomicReference<>();
        ChatModel model = new ChatModel() {
            @Override
            public ChatResponse chat(ChatRequest request) {
                seen.set(request);
                return ChatResponse.builder()
                        .aiMessage(new AiMessage("answer"))
                        .tokenUsage(new TokenUsage(11, 5))
                        .build();
            }
        };
        LangChain4jLlmChatClient client = new LangChain4jLlmChatClient(Map.of("chat-1", model));
        LlmChatResult result = client.chat("chat-1", ChannelRequest.of("hello"));
        assertEquals("answer", result.text());
        assertEquals(11, result.inputTokens());
        assertEquals(5, result.outputTokens());
        UserMessage message = (UserMessage) seen.get().messages().getFirst();
        assertEquals("hello", message.singleText());
    }

    @Test
    void defaultsMissingTokenUsageToZero() {
        ChatModel model = new ChatModel() {
            @Override
            public ChatResponse chat(ChatRequest request) {
                return ChatResponse.builder().aiMessage(new AiMessage("answer")).build();
            }
        };
        LlmChatResult result = new LangChain4jLlmChatClient(Map.of("chat-1", model))
                .chat("chat-1", ChannelRequest.of("hello"));
        assertEquals(0, result.inputTokens());
        assertEquals(0, result.outputTokens());
    }

    @Test
    void rejectsUnconfiguredModels() {
        LangChain4jLlmChatClient client = new LangChain4jLlmChatClient(Map.of());
        assertEquals(PluginErrorCode.LLM_CLIENT_NOT_CONFIGURED,
                assertThrows(BizException.class,
                        () -> client.chat("missing", ChannelRequest.of("hello"))).errorCode());
    }

    @Test
    void buildsOpenAiCompatibleClientsFromConfiguration() {
        LangChain4jLlmChatClient client = LangChain4jLlmChatClient.openAiCompatible(
                "http://localhost:1/v1", "test-key", "chat-1");
        assertNotNull(client);
        assertEquals(PluginErrorCode.LLM_CLIENT_NOT_CONFIGURED,
                assertThrows(BizException.class,
                        () -> client.chat("other", ChannelRequest.of("hello"))).errorCode());
        assertThrows(BizException.class,
                () -> LangChain4jLlmChatClient.openAiCompatible(" ", "test-key", "chat-1"));
    }
}
