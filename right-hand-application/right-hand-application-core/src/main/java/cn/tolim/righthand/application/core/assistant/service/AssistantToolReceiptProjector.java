package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.effect.VerifiedRuntimeToolEffect;
import com.alibaba.fastjson2.JSONObject;
import java.util.Set;

public interface AssistantToolReceiptProjector {
    Set<String> supportedToolCodes();

    JSONObject projectCurrentReceipt(VerifiedRuntimeToolEffect effect);
}
