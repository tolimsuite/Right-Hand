package cn.tolim.righthand.application.core.model.probe.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import cn.tolim.righthand.application.core.media.provider.ViduStatusMapper;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONObject;
import java.util.Objects;

public abstract class AbstractViduProbe extends AbstractReadOnlyProbe {

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        return ProviderEndpointUtils.normalizeTaskQueryTemplate(provider.getTaskQuerySuffix())
                .replace("%s", ProbeHttpSupport.randomNumericTaskId());
    }

    @Override
    protected void applyAuth(cn.hutool.http.HttpRequest request, RightHandAiProvider provider) {
        ProbeHttpSupport.applyAuth(request, provider, "Authorization", ViduConstants.AUTH_TOKEN_PREFIX);
    }

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        if (ProbeBusinessResponseSupport.isKnownTaskMissing(response.body())) {
            return ProbeResult.ok(Messages.get(
                    "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
        }
        JSONObject root = ProbeHttpSupport.parseObject(response.body());
        if (ProbeHttpSupport.isHttpSuccess(response)
                && Objects.nonNull(root)
                && ViduStatusMapper.isKnownState(resolveStatus(root))) {
            return ProbeResult.ok(Messages.get(
                    "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
        }
        return ProbeHttpSupport.unexpected(response);
    }

    private String resolveStatus(JSONObject root) {
        String status = root.getString("status");
        if (StrUtil.isBlank(status)) {
            status = root.getString("state");
        }
        if (StrUtil.isBlank(status)) {
            status = root.getString("task_status");
        }
        JSONObject data = root.getJSONObject("data");
        if (StrUtil.isBlank(status) && Objects.nonNull(data)) {
            status = data.getString("status");
        }
        if (StrUtil.isBlank(status) && Objects.nonNull(data)) {
            status = data.getString("state");
        }
        return status;
    }
}
