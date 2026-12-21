package cn.tolim.righthand.application.core.model.probe.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.util.Objects;

abstract class AbstractConfigurableAsyncMediaProbe extends AbstractReadOnlyProbe {

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        String derived = ProbeHttpSupport.deriveSiblingPath(
                model == null ? null : model.getApiSuffix(), "/v1/models", knownSubmitEndings());
        return StrUtil.blankToDefault(derived, "/v1/models");
    }

    protected abstract String[] knownSubmitEndings();

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        if (!ProbeHttpSupport.isHttpSuccess(response)) {
            return ProbeHttpSupport.unexpected(response);
        }
        JSONObject root = ProbeHttpSupport.parseObject(response.body());
        JSONArray data = root == null ? null : root.getJSONArray("data");
        if (data == null) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"),
                    ProbeHttpSupport.detail(response));
        }
        String expected = ProbeHttpSupport.resolveModelCode(model);
        if (StrUtil.isBlank(expected)) {
            return ProbeResult.ok(Messages.get(
                    "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
        }
        for (Object item : data) {
            if (item instanceof JSONObject object && Objects.equals(expected, StrUtil.trim(object.getString("id")))) {
                return ProbeResult.ok(Messages.get(
                        "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.2"));
            }
        }
        return ProbeResult.fail(
                Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"),
                Messages.get("error.application_core.model.probe.impl.abstract_configurable_async_media_probe.2"));
    }
}
