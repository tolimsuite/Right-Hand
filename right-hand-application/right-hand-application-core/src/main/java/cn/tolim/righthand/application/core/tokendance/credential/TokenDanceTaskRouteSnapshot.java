package cn.tolim.righthand.application.core.tokendance.credential;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

public final class TokenDanceTaskRouteSnapshot {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private TokenDanceTaskRouteSnapshot() {}

    public static String capture(AiModelConfigVo config) {
        if (config == null || !"tokendance".equalsIgnoreCase(config.getProviderCode())) return null;
        if (config.getProviderId() == null || config.getCredentialVersion() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.credential.token_dance_credential_store.2"));
        }
        ObjectNode snapshot = MAPPER.valueToTree(config);
        if (config.getResolvedDefinition() != null)
            snapshot.set("taskCapabilityDefinition", MAPPER.valueToTree(config.getResolvedDefinition()));
        ObjectNode extensions = MAPPER.createObjectNode();
        for (String field :
                java.util.List.of("extraHeadersJson", "extraBodyJson", "extraQueryJson", "modelExtraBodyJson")) {
            if (snapshot.hasNonNull(field)) extensions.set(field, snapshot.get(field));
        }
        if (!extensions.isEmpty()) {
            if (extensions.toString().length() > 100000)
                throw new ServiceException(
                        Messages.get("error.application_core.tokendance.credential.token_dance_task_route_snapshot.1"));
            snapshot.set("routeExtensions", extensions);
        }
        snapshot.remove(java.util.List.of(
                "apiKey", "apiSecret", "extraHeadersJson", "extraBodyJson", "extraQueryJson", "modelExtraBodyJson"));
        return snapshot.toString();
    }

    public static AiModelConfigVo restore(String json, TokenDanceCredentialStore store) {
        try {
            ObjectNode snapshot = (ObjectNode) MAPPER.readTree(json);
            var extensions = snapshot.remove("routeExtensions");
            var definition = snapshot.remove("taskCapabilityDefinition");
            AiModelConfigVo config = MAPPER.treeToValue(snapshot, AiModelConfigVo.class);
            if (definition != null && !definition.isNull())
                config.setResolvedDefinition(MAPPER.treeToValue(
                        definition,
                        cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition.class));
            if (!"tokendance".equalsIgnoreCase(config.getProviderCode())
                    || config.getProviderId() == null
                    || config.getCredentialVersion() == null)
                throw new ServiceException(
                        Messages.get("error.application_core.tokendance.credential.token_dance_task_route_snapshot.2"));
            if (extensions != null && !extensions.isNull()) {
                config.setExtraHeadersJson(extensions.path("extraHeadersJson").asText(null));
                config.setExtraBodyJson(extensions.path("extraBodyJson").asText(null));
                config.setExtraQueryJson(extensions.path("extraQueryJson").asText(null));
                config.setModelExtraBodyJson(
                        extensions.path("modelExtraBodyJson").asText(null));
            }
            ResolvedTokenDanceCredential credential =
                    store.requireVersion(config.getProviderId(), config.getCredentialVersion());
            config.setApiKey(credential.getApiKey());
            config.setApiSecret(null);
            return config;
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.credential.token_dance_task_route_snapshot.2"));
        }
    }
}
