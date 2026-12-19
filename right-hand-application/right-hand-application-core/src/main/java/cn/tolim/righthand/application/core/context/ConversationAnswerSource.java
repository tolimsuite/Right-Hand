package cn.tolim.righthand.application.core.context;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;

public final class ConversationAnswerSource {
    private ConversationAnswerSource() {}

    public static String serialize(
            String historicalContextDigest, String questionBundleJson, String acceptedAnswersJson) {
        JSONObject source = new JSONObject();
        source.put("historicalContextDigest", historicalContextDigest);
        appendAnswers(source, questionBundleJson, acceptedAnswersJson);
        return source.toJSONString();
    }

    public static String serialize(String questionBundleJson, String acceptedAnswersJson) {
        JSONObject source = new JSONObject();
        appendAnswers(source, questionBundleJson, acceptedAnswersJson);
        return source.toJSONString();
    }

    private static void appendAnswers(JSONObject source, String questionBundleJson, String acceptedAnswersJson) {
        if (questionBundleJson == null || acceptedAnswersJson == null)
            throw new IllegalArgumentException("CONVERSATION_ANSWER_SOURCE_UNAVAILABLE");
        source.put("questions", JSON.parse(questionBundleJson));
        source.put("acceptedAnswers", JSON.parse(acceptedAnswersJson));
    }
}
