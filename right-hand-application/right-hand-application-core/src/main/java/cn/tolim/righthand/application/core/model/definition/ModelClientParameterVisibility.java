package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import com.alibaba.fastjson2.JSON;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Keeps the user catalog free of raw URL controls that the generation boundary must reject. */
public final class ModelClientParameterVisibility {
    private static final Set<String> CANVAS_MANAGED_INPUT_KEYS = Set.of(
            "image",
            "images",
            "image_list",
            "imageurl",
            "image_url",
            "referenceimageurl",
            "element_list",
            "input",
            "inputs",
            "first_frame",
            "last_frame",
            "first_frame_image",
            "last_frame_image",
            "first_frame_img",
            "last_frame_img",
            "img_id",
            "img_ids",
            "image_references",
            "subjects",
            "submitted",
            "videos");

    private static final Set<String> MEDIA_WIDGETS = Set.of("image", "media", "video", "audio", "file");

    private static final Set<String> CANVAS_AUDIO_FILE_MODES = Set.of("dubbing", "text_to_speech", "text_to_music");

    private ModelClientParameterVisibility() {}

    public record Result(List<ModelParameter> parameters, List<Map<String, String>> hiddenUnsupported) {}

    public static Result sanitize(List<ModelParameter> source) {
        return sanitize(source, null, null);
    }

    public static Result sanitize(List<ModelParameter> source, String modelType, String generateMode) {
        if (source == null || source.isEmpty()) return new Result(source, List.of());
        List<ModelParameter> parameters = new ArrayList<>(source.size());
        List<Map<String, String>> hidden = new ArrayList<>();
        boolean audioFileSlot =
                "audio".equalsIgnoreCase(lower(modelType)) && CANVAS_AUDIO_FILE_MODES.contains(lower(generateMode));
        for (ModelParameter parameter : source) {
            ModelParameter copy = copy(parameter);
            sanitizeField(copy, copy == null ? "" : copy.getName(), hidden, audioFileSlot);
            parameters.add(copy);
        }
        return new Result(parameters, hidden);
    }

    private static void sanitizeField(
            ModelParameter field, String path, List<Map<String, String>> hidden, boolean audioFileSlot) {
        if (field == null) return;
        String name = lower(field.getName());
        String widget = lower(field.getWidget());
        if (!"hidden".equals(widget)
                && (name.endsWith("url") || name.endsWith("_url"))
                && !CANVAS_MANAGED_INPUT_KEYS.contains(name)
                && !MEDIA_WIDGETS.contains(widget)
                && !(audioFileSlot && "audiourl".equals(name))) {
            field.setWidget("hidden");
            Map<String, String> note = new LinkedHashMap<>();
            note.put("path", path);
            note.put("reasonCode", "raw_media_url_requires_resource_channel");
            note.put("reason", "普通用户没有可绑定的安全资源通道，隐藏原始 URL 输入；服务端仍拒绝直接传入受保护 URL 字段");
            hidden.add(note);
        }
        if (field.getProperties() != null) {
            List<ModelParameter> children =
                    new ArrayList<>(field.getProperties().size());
            for (ModelParameter child : field.getProperties()) {
                ModelParameter copied = copy(child);
                sanitizeField(copied, path + "." + (copied == null ? "" : copied.getName()), hidden, audioFileSlot);
                children.add(copied);
            }
            field.setProperties(children);
        }
        if (field.getItems() != null) {
            ModelParameter item = copy(field.getItems());
            sanitizeField(item, path + "[]", hidden, audioFileSlot);
            field.setItems(item);
        }
    }

    private static ModelParameter copy(ModelParameter parameter) {
        if (parameter == null) return null;
        return JSON.parseObject(JSON.toJSONString(parameter), ModelParameter.class);
    }

    private static String lower(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
