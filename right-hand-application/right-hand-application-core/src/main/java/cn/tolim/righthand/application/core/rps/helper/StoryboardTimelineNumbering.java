package cn.tolim.righthand.application.core.rps.helper;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;

public final class StoryboardTimelineNumbering {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private StoryboardTimelineNumbering() {}

    public static void synchronize(RightHandStoryboard storyboard, long sortOrder) {
        storyboard.setSortOrder(sortOrder);
        if (StrUtil.isBlank(storyboard.getTitle()) || storyboard.getTitle().matches("^分镜脚本\\d+$")) {
            storyboard.setTitle(String.format("分镜脚本%03d", sortOrder));
        }
        Map<String, Object> params = new LinkedHashMap<>();
        if (StrUtil.isNotBlank(storyboard.getScriptParams())) {
            try {
                params = OBJECT_MAPPER.readValue(
                        storyboard.getScriptParams(),
                        OBJECT_MAPPER
                                .getTypeFactory()
                                .constructMapType(LinkedHashMap.class, String.class, Object.class));
            } catch (Exception e) {
                throw new ServiceException(
                        Messages.get("error.application_core.rps.helper.storyboard_timeline_numbering.1"));
            }
        }
        params.put("镜号", String.format("%03d", sortOrder));
        try {
            storyboard.setScriptParams(OBJECT_MAPPER.writeValueAsString(params));
        } catch (Exception e) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.helper.storyboard_timeline_numbering.1"));
        }
    }
}
