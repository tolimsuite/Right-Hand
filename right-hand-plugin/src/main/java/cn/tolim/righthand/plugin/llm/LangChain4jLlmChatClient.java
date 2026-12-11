package cn.tolim.righthand.plugin.llm;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.ChannelRequest;
import cn.tolim.righthand.plugin.PluginErrorCode;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.output.TokenUsage;

import java.util.Map;

public final class LangChain4jLlmChatClient implements LlmChatClient {

    private final Map<String, ChatModel> models;

    public LangChain4jLlmChatClient(Map<String, ChatModel> models) {
        this.models = Map.copyOf(Validate.notNull(models, "models"));
    }

    public static LangChain4jLlmChatClient openAiCompatible(String baseUrl, String apiKey, String modelId) {
        ChatModel model = OpenAiChatModel.builder()
                .baseUrl(Validate.notBlank(baseUrl, "baseUrl"))
                .apiKey(Validate.notBlank(apiKey, "apiKey"))
                .modelName(Validate.notBlank(modelId, "modelId"))
                .build();
        return new LangChain4jLlmChatClient(Map.of(modelId, model));
    }

    @Override
    public LlmChatResult chat(String modelId, ChannelRequest request) {
        ChatModel model = models.get(modelId);
        if (model == null) {
            throw new BizException(PluginErrorCode.LLM_CLIENT_NOT_CONFIGURED, modelId);
        }
        ChatResponse response = model.chat(ChatRequest.builder()
                .messages(UserMessage.from(request.prompt()))
                .build());
        TokenUsage usage = response.tokenUsage();
        int inputTokens = usage == null || usage.inputTokenCount() == null ? 0 : usage.inputTokenCount();
        int outputTokens = usage == null || usage.outputTokenCount() == null ? 0 : usage.outputTokenCount();
        return new LlmChatResult(response.aiMessage().text(), inputTokens, outputTokens);
    }
}
