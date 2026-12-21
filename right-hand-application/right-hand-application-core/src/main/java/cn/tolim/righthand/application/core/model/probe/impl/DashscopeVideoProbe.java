package cn.tolim.righthand.application.core.model.probe.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONObject;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class DashscopeVideoProbe extends AbstractReadOnlyProbe {

    private static final Set<String> KNOWN_TASK_STATUSES =
            Set.of("PENDING", "RUNNING", "SUCCEEDED", "FAILED", "CANCELED", "UNKNOWN");

    @Override
    public String protocol() {
        return "dashscope-video";
    }

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        return ProviderEndpointUtils.normalizeTaskQueryTemplate(provider.getTaskQuerySuffix())
                .replace("%s", ProbeHttpSupport.randomProbeId());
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
                && isKnownTaskStatus(resolveTaskStatus(root))) {
            return ProbeResult.ok(Messages.get(
                    "message.application_core.model.probe.impl.abstract_configurable_async_media_probe.1"));
        }
        return ProbeHttpSupport.unexpected(response);
    }

    private String resolveTaskStatus(JSONObject root) {
        JSONObject output = root.getJSONObject("output");
        if (Objects.nonNull(output) && StrUtil.isNotBlank(output.getString("task_status"))) {
            return output.getString("task_status");
        }
        if (StrUtil.isNotBlank(root.getString("task_status"))) {
            return root.getString("task_status");
        }
        JSONObject data = root.getJSONObject("data");
        return Objects.isNull(data) ? null : data.getString("task_status");
    }

    private boolean isKnownTaskStatus(String status) {
        return StrUtil.isNotBlank(status)
                && KNOWN_TASK_STATUSES.contains(status.trim().toUpperCase(Locale.ROOT));
    }
}
