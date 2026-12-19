package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import com.alibaba.fastjson2.JSONObject;
import java.util.List;
import java.util.Set;

public interface AssistantReferenceMediaAdapter {
    boolean supports(String source);

    List<MediaTextGenerateRequest.TextContentPart> adapt(Long actor, JSONObject reference, Set<String> modalities);
}
