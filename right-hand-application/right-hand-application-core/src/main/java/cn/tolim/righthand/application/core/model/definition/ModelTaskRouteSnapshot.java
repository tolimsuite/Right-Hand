package cn.tolim.righthand.application.core.model.definition;

import cn.hutool.core.bean.BeanUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONWriter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ModelTaskRouteSnapshot {
    private static final Set<String> FIELDS = Set.of(
            "id",
            "providerId",
            "modelCode",
            "modelName",
            "modelType",
            "realModelCode",
            "capabilityCode",
            "bindingCode",
            "configVersion",
            "dedicatedConnectionRevision",
            "officialRelayCredentialId",
            "officialRelayProviderId",
            "officialRelayUpstream",
            "generateMode",
            "protocol",
            "invocationMode",
            "heartRouteKey",
            "apiSuffix",
            "apiVersion",
            "taskQuerySuffix",
            "capabilityJson",
            "paramMappingJson",
            "modelExtraBodyJson",
            "billingMode",
            "billingRuleJson",
            "billingVersion",
            "billingMultiplier",
            "costCredits",
            "isFree",
            "baseUrl",
            "providerCode",
            "authHeader",
            "authPrefix",
            "extraHeadersJson",
            "extraQueryJson",
            "extraBodyJson",
            "requestMappings");

    private ModelTaskRouteSnapshot() {}

    public static String capture(AiModelConfigVo config) {
        if (config == null) return null;
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("snapshotKind", "model-capability");
        snapshot.put("resolvedDefinition", config.getResolvedDefinition());
        snapshot.put("businessDefaultsJson", config.getBusinessDefaultsJson());
        snapshot.put("businessFuncCode", config.getBusinessFuncCode());
        for (String field : FIELDS) snapshot.put(field, BeanUtil.getProperty(config, field));
        for (String field : ModelInvocationResolver.PRESENTATION_FIELDS)
            snapshot.put(field, BeanUtil.getProperty(config, field));
        String json = JSON.toJSONString(snapshot, JSONWriter.Feature.WriteMapNullValue);
        if (json.length() > 100000) {
            log.info(Messages.get("log.application_core.model.definition.model_task_route_snapshot.1", config.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.model.definition.model_task_route_snapshot.1"));
        }
        return json;
    }

    public static boolean supports(String json) {
        if (json == null || json.isBlank()) return false;
        JSONObject snapshot = JSON.parseObject(json);
        return snapshot != null && "model-capability".equals(snapshot.getString("snapshotKind"));
    }

    public static AiModelConfigVo restore(String json, AiModelConfigVo credentials) {
        if (credentials == null)
            throw new ServiceException(
                    Messages.get("error.application_core.model.definition.model_task_route_snapshot.2"));
        JSONObject snapshot = JSON.parseObject(json);
        if (snapshot.containsKey("baseUrl")
                && !Objects.equals(snapshot.getString("baseUrl"), credentials.getBaseUrl())) {
            log.info(Messages.get(
                    "log.application_core.model.definition.model_task_route_snapshot.2", credentials.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.model.definition.model_task_route_snapshot.3"));
        }
        if (!Objects.equals(snapshot.getLong("providerId"), credentials.getProviderId())) {
            log.info(Messages.get(
                    "log.application_core.model.definition.model_task_route_snapshot.3", credentials.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.model.definition.model_task_route_snapshot.4"));
        }
        for (String field : FIELDS)
            if (!"requestMappings".equals(field) && snapshot.containsKey(field))
                BeanUtil.setProperty(credentials, field, snapshot.get(field));
        if (snapshot.getJSONArray("requestMappings") != null)
            credentials.setRequestMappings(
                    snapshot.getJSONArray("requestMappings").toJavaList(ModelProtocolBinding.FieldMapping.class));
        credentials.setResolvedDefinition(snapshot.getObject("resolvedDefinition", ModelCapabilityDefinition.class));
        credentials.setBusinessDefaultsJson(snapshot.getString("businessDefaultsJson"));
        credentials.setBusinessFuncCode(snapshot.getString("businessFuncCode"));
        ModelInvocationResolver.applyPresentation(credentials, snapshot);
        return credentials;
    }
}
