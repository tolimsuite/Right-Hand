package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import com.alibaba.fastjson2.JSONObject;
import java.util.List;
import java.util.Set;

public interface AssistantExecutionMediaAdapter {
    List<MediaTextGenerateRequest.TextContentPart> adapt(Long actor, JSONObject context, Set<String> modalities);
}
