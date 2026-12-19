package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import java.util.Objects;

public final class ModelCodeResolver {

    private ModelCodeResolver() {}

    public static String resolveUpstreamModel(AiModelConfigVo modelConfig, String requestModelName) {
        String configReal = null;
        String displayCode = null;
        if (Objects.nonNull(modelConfig)) {
            displayCode = modelConfig.getModelCode();
            configReal = StrUtil.isNotBlank(modelConfig.getRealModelCode())
                    ? modelConfig.getRealModelCode()
                    : modelConfig.getModelCode();
        }

        if (StrUtil.isNotBlank(requestModelName) && !StrUtil.equals(requestModelName, displayCode)) {
            return requestModelName;
        }

        return configReal;
    }
}
