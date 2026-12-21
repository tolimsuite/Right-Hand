package cn.tolim.righthand.application.core.model.probe.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.provider.impl.AgnesVideo25RequestBuilder;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONObject;
import java.util.Objects;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class AgnesProbe extends AbstractReadOnlyProbe {

    private static final String PROVIDER_CODE = "agnes";
    private static final String VIDEO_PROTOCOL = "agnes-video";
    private static final Pattern TASK_MISSING_WITH_REQUEST_ID =
            Pattern.compile("task not found \\(request id: [A-Za-z0-9_-]+\\)", Pattern.CASE_INSENSITIVE);

    @Override
    public String protocol() {
        return null;
    }

    @Override
    public String providerCode() {
        return PROVIDER_CODE;
    }

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        String path = ProviderEndpointUtils.normalizeTaskQueryTemplate(provider.getTaskQuerySuffix())
                .replace("%s", ProbeHttpSupport.randomProbeId());
        return AgnesVideo25RequestBuilder.appendModelName(path, model == null ? null : model.getRealModelCode());
    }

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        if (ProbeBusinessResponseSupport.isKnownTaskMissing(response.body()) || isTaskMissingWithRequestId(response)) {
            return success(model);
        }
        JSONObject root = ProbeHttpSupport.parseObject(response.body());
        if (ProbeHttpSupport.isHttpSuccess(response)
                && Objects.nonNull(root)
                && (root.containsKey("id") || root.containsKey("task_id") || root.containsKey("video_id"))
                && root.containsKey("status")) {
            return success(model);
        }
        return ProbeHttpSupport.unexpected(response);
    }

    private boolean isTaskMissingWithRequestId(ProbeHttpResponse response) {
        if (response.status() != 404) {
            return false;
        }
        JSONObject root = ProbeHttpSupport.parseObject(response.body());
        JSONObject error = root == null ? null : root.getJSONObject("error");
        return error != null
                && Objects.equals("404", error.getString("code"))
                && TASK_MISSING_WITH_REQUEST_ID
                        .matcher(StrUtil.trimToEmpty(error.getString("message")))
                        .matches();
    }

    private ProbeResult success(RightHandAiModel model) {
        if (Objects.nonNull(model) && Objects.equals(VIDEO_PROTOCOL, model.getProtocol())) {
            return ProbeResult.ok(Messages.get(
                    "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
        }
        ProbeResult result = ProbeResult.ok(Messages.get("message.application_core.model.probe.impl.agnes_probe.1"));
        result.setDetail(Messages.get("error.application_core.model.probe.impl.agnes_probe.1"));
        return result;
    }
}
