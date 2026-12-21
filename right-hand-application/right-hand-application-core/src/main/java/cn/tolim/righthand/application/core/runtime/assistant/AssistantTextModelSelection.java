package cn.tolim.righthand.application.core.runtime.assistant;

import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import org.springframework.beans.BeanUtils;

public final class AssistantTextModelSelection {
    private AssistantTextModelSelection() {}

    public static AssistantLoopBinding select(AssistantLoopBinding binding, String requested) {
        if (requested == null) return binding;
        JSONObject config = JSON.parseObject(binding.getModelConfigJson());
        if (requested.isBlank()
                || config == null
                || config.getJSONArray("selectableModelCodes") == null
                || !config.getJSONArray("selectableModelCodes").contains(requested))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.assistant.assistant_text_model_selection.1"));
        config.put("defaultModelCode", requested);
        AssistantLoopBinding selected = new AssistantLoopBinding();
        BeanUtils.copyProperties(binding, selected);
        selected.setModelConfigJson(config.toJSONString());
        return selected;
    }

    public static AssistantLoopBinding forRequest(AssistantLoopBinding binding, String requestJson) {
        JSONObject request = JSON.parseObject(requestJson);
        return select(binding, request == null ? null : request.getString("_selectedTextModelCode"));
    }
}
