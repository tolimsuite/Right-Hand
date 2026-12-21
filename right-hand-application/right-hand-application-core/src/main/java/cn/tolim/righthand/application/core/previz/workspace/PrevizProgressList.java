package cn.tolim.righthand.application.core.previz.workspace;

import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.util.Set;

public final class PrevizProgressList {
    private PrevizProgressList() {}

    public static JSONObject validate(JSONObject input) {
        if (input == null
                || !input.keySet().equals(Set.of("todos"))
                || !(input.get("todos") instanceof JSONArray items))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.previz.workspace.previz_progress_list.1"));
        JSONArray result = new JSONArray();
        boolean active = false;
        for (Object raw : items) {
            if (!(raw instanceof JSONObject item)
                    || !item.keySet().equals(Set.of("title", "status"))
                    || !(item.get("title") instanceof String title)
                    || title.isBlank()
                    || !(item.get("status") instanceof String status)
                    || !Set.of("pending", "in_progress", "done").contains(status))
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.previz.workspace.previz_progress_list.2"));
            if ("in_progress".equals(status)) {
                if (active) status = "pending";
                else active = true;
            }
            result.add(JSONObject.of("title", title, "status", status));
        }
        return JSONObject.of("todos", result, "authoritativeCompletion", false);
    }
}
