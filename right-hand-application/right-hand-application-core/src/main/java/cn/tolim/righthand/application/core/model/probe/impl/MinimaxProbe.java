package cn.tolim.righthand.application.core.model.probe.impl;

import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class MinimaxProbe extends AbstractReadOnlyProbe {

    private static final String PROVIDER_CODE = "minimax";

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
        String template = ProviderEndpointUtils.normalizeTaskQueryTemplate(provider.getTaskQuerySuffix());
        String listPath = template.replaceAll("/%s(?:\\?.*)?$", "");
        if (Objects.equals(listPath, template)) {
            throw new IllegalArgumentException("查询路径无法推导列表");
        }
        return ProbeHttpSupport.addQuery(listPath, "page_num", "1") + "&page_size=1";
    }

    @Override
    protected ProbeResult interpret(RightHandAiModel model, RightHandAiProvider provider, ProbeHttpResponse response) {
        if (!ProbeHttpSupport.isHttpSuccess(response)) {
            return ProbeHttpSupport.unexpected(response);
        }
        JSONObject root = ProbeHttpSupport.parseObject(response.body());
        if (Objects.isNull(root)) {
            return ProbeHttpSupport.unexpected(response);
        }
        JSONArray items = root.getJSONArray("items");
        if (Objects.nonNull(items)) {
            return ProbeResult.ok("鉴权查询正常");
        }
        return ProbeHttpSupport.unexpected(response);
    }
}
