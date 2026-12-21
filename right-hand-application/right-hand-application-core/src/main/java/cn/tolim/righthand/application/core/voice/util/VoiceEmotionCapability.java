package cn.tolim.righthand.application.core.voice.util;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class VoiceEmotionCapability {
    private VoiceEmotionCapability() {}

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String CAPABILITY_KEY_EMOTIONS = "emotions";

    private static final Map<String, String> EMOTION_LABELS = buildLabels();

    private static Map<String, String> buildLabels() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("happy", "开心");
        m.put("sad", "悲伤");
        m.put("angry", "愤怒");
        m.put("fearful", "恐惧");
        m.put("disgusted", "厌恶");
        m.put("surprised", "惊讶");
        m.put("calm", "中性");
        m.put("fluent", "生动");
        m.put("whisper", "低语");
        m.put("fear", "恐惧");
        m.put("hate", "厌恶");
        m.put("excited", "激动");
        m.put("coldness", "冷漠");
        m.put("neutral", "中性");
        m.put("depressed", "沮丧");
        m.put("lovey-dovey", "撒娇");
        m.put("shy", "害羞");
        m.put("comfort", "安慰鼓励");
        m.put("tension", "咆哮/焦急");
        m.put("tender", "温柔");
        m.put("storytelling", "讲故事");
        m.put("radio", "情感电台");
        m.put("magnetic", "磁性");
        m.put("advertising", "广告营销");
        m.put("vocal-fry", "气泡音");
        m.put("ASMR", "低语(ASMR)");
        m.put("news", "新闻播报");
        m.put("entertainment", "娱乐八卦");
        m.put("dialect", "方言");
        m.put("chat", "对话/闲聊");
        m.put("warm", "温暖");
        m.put("affectionate", "深情");
        m.put("authoritative", "权威");
        return m;
    }

    public static List<String> parseModelEmotions(String capabilityJson) {
        List<String> list = new ArrayList<>();
        if (StrUtil.isBlank(capabilityJson)) {
            return list;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(capabilityJson);
            JsonNode arr = root.get(CAPABILITY_KEY_EMOTIONS);
            if (Objects.nonNull(arr) && arr.isArray()) {
                for (JsonNode n : arr) {
                    if (Objects.nonNull(n) && !n.isNull() && StrUtil.isNotBlank(n.asText())) {
                        String code = n.asText().trim();
                        if (!list.contains(code)) {
                            list.add(code);
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.voice.util.voice_emotion_capability.1",
                    StrUtil.brief(capabilityJson, 80),
                    e.getMessage()));
        }
        return list;
    }

    public static String labelOf(String code) {
        if (StrUtil.isBlank(code)) {
            return code;
        }
        return EMOTION_LABELS.getOrDefault(code.trim(), code.trim());
    }
}
