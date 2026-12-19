package cn.tolim.righthand.application.core.tokendance.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import org.springframework.core.io.ClassPathResource;

final class TokenDanceCompatibilityPolicy {
    private static final JsonNode LOCAL = load();

    private TokenDanceCompatibilityPolicy() {}

    static String blockedReason(JsonNode bundle, String modelId) {
        JsonNode local = LOCAL.path("models").path(modelId);
        if (local.path("importBlocked").asBoolean(false)) {
            return local.path("reason").asText("不兼容 右手 AI，禁止导入");
        }
        JsonNode remote =
                bundle.path("rightHandCompatibilityPolicy").path("models").path(modelId);
        return remote.path("importBlocked").asBoolean(false)
                ? remote.path("reason").asText("不兼容 右手 AI，禁止导入")
                : null;
    }

    static JsonNode bundled() {
        return LOCAL.deepCopy();
    }

    private static JsonNode load() {
        try (InputStream input =
                new ClassPathResource("tokendance/catalog/incompatibility-policy.json").getInputStream()) {
            JsonNode policy = new ObjectMapper().readTree(input);
            if (policy.path("schemaVersion").asInt() != 1
                    || !policy.path("models").isObject()) {
                throw new IllegalStateException("兼容策略格式无效");
            }
            return policy;
        } catch (Exception exception) {
            throw new IllegalStateException("兼容策略加载失败", exception);
        }
    }
}
