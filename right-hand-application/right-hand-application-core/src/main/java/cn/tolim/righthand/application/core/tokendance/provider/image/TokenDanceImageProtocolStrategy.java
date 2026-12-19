package cn.tolim.righthand.application.core.tokendance.provider.image;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import java.util.Map;

interface TokenDanceImageProtocolStrategy {
    String protocol();

    String endpoint();

    Map<String, Object> buildBody(AiModelConfigVo modelConfig, MediaImageGenerateRequest request);
}
