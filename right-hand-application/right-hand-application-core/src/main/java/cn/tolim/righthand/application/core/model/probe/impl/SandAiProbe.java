package cn.tolim.righthand.application.core.model.probe.impl;

import cn.tolim.righthand.application.core.media.provider.impl.SandNativeVideoProviderClient;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

@Component
public class SandAiProbe extends AbstractReadOnlyProbe {
    @Override
    public String protocol() {
        return null;
    }

    @Override
    public String providerCode() {
        return "sand_ai";
    }

    @Override
    public boolean requiresModel() {
        return true;
    }

    @Override
    public boolean supportsModel(RightHandAiModel model) {
        return model != null && SandNativeVideoProviderClient.PROTOCOL.equals(model.getProtocol());
    }

    @Override
    protected String resolvePath(RightHandAiModel model, RightHandAiProvider provider) {
        long id = ThreadLocalRandom.current().nextLong(1_000_000_000_000_000_000L, Long.MAX_VALUE);
        return ProviderEndpointUtils.normalizeTaskQueryTemplate(provider.getTaskQuerySuffix())
                .replace("%s", Long.toString(id));
    }

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        var root = ProbeHttpSupport.parseObject(response.body());
        String code = root == null ? null : root.getString("code");
        if (response.status() == 404 && "generation_not_found".equals(code)) {
            return ProbeResult.ok(Messages.get("message.application_core.model.probe.impl.sand_ai_probe.1"));
        }
        return ProbeHttpSupport.unexpected(response);
    }
}
