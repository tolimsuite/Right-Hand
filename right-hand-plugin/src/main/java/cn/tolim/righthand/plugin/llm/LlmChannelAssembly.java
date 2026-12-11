package cn.tolim.righthand.plugin.llm;

import cn.tolim.righthand.communal.validation.Validate;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class LlmChannelAssembly {

    private LlmChannelAssembly() {
    }

    public static Map<String, LlmChatClient> assembleByChannelName(List<LlmModelConfig> configs,
                                                                  SecretResolver secretResolver) {
        Validate.notNull(configs, "configs");
        Validate.notNull(secretResolver, "secretResolver");
        Map<String, List<LlmModelConfig>> byChannel = configs.stream()
                .collect(Collectors.groupingBy(LlmModelConfig::channelName, LinkedHashMap::new,
                        Collectors.toList()));
        Map<String, LlmChatClient> clients = new LinkedHashMap<>();
        byChannel.forEach((channelName, models) -> clients.put(channelName, client(models, secretResolver)));
        return Collections.unmodifiableMap(clients);
    }

    private static LlmChatClient client(List<LlmModelConfig> models, SecretResolver secretResolver) {
        Map<String, ChatModel> chatModels = new LinkedHashMap<>();
        for (LlmModelConfig model : models) {
            String apiKey = secretResolver.resolve(
                    Validate.notBlank(model.apiKeyCiphertext(), "apiKeyCiphertext"));
            chatModels.put(model.modelId(), OpenAiChatModel.builder()
                    .baseUrl(Validate.notBlank(model.baseUrl(), "baseUrl"))
                    .apiKey(Validate.notBlank(apiKey, "apiKey"))
                    .modelName(model.modelId())
                    .build());
        }
        return new LangChain4jLlmChatClient(chatModels);
    }
}
