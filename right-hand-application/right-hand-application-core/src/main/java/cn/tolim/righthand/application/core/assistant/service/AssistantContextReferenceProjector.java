package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.scope.ResolvedContextRef;
import com.alibaba.fastjson2.JSONObject;

public interface AssistantContextReferenceProjector {
    boolean supports(String kind);

    JSONObject project(Long userId, ResolvedContextRef reference, int ordinal);
}
