package com.righthand.server;

import static org.assertj.core.api.Assertions.assertThat;

import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelProviderEntity;
import com.righthand.model.infrastructure.persistence.ModelProviderRepository;
import com.righthand.model.service.ModelCatalogService;
import com.righthand.model.service.TextModelSpec;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class TokenHubProviderWiringIntegrationTest {
    @Autowired
    private List<TextProviderClient> textProviderClients;

    @Autowired
    private ModelCatalogService modelCatalogService;

    @Autowired
    private ModelProviderRepository providerRepository;

    @Autowired
    private AiModelRepository modelRepository;

    @Test
    void tokenHubChatProtocolIsRegisteredAndCallableThroughSpring() throws Exception {
        TextProviderClient client = textProviderClients.stream()
                .filter(candidate -> "tokenhub-chat".equals(candidate.protocol()))
                .findFirst()
                .orElseThrow();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] response = "{\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"TokenHub mock answer\"}}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        server.start();
        try {
            TextProviderResult result = client.complete(new TextProviderRequest(
                    "tokenhub",
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                    "tokenhub-test-key",
                    "hy3-test",
                    List.of(new TextProviderMessage("user", "Hi"))));
            assertThat(result.content()).isEqualTo("TokenHub mock answer");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void modelCatalogResolvesTokenHubProviderProtocolAndConnection() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String modelCode = "tokenhub-model-" + suffix;
        ModelProviderEntity provider = providerRepository.save(new ModelProviderEntity(
                "tokenhub-provider-" + suffix,
                "Tencent TokenHub",
                "tokenhub-chat",
                "https://tokenhub.tencentmaas.com/v1",
                "TOKENHUB_API_KEY",
                true,
                Instant.now()));
        modelRepository.save(new AiModelEntity(
                provider.getId(),
                modelCode,
                "TokenHub test model",
                "TEXT",
                new BigDecimal("0.0100"),
                true,
                Instant.now()));

        TextModelSpec spec = modelCatalogService.requireTextModel(modelCode);

        assertThat(spec.protocol()).isEqualTo("tokenhub-chat");
        assertThat(spec.baseUrl()).isEqualTo("https://tokenhub.tencentmaas.com/v1");
        assertThat(spec.providerCode()).isEqualTo("tokenhub-provider-" + suffix);
    }
}
