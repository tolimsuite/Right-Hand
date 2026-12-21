package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest.TextMessageItem;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

public final class TextToolResultSupport {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String KEY = "textToolMessage";

    private TextToolResultSupport() {}

    public static void capture(RightHandMediaTask task, TextMessageItem message) {
        if (message == null) return;
        try {
            var live = JSON.valueToTree(message);
            if (live.toString().length() > 4_000_000)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.text_tool_result_support.1"));
            if (message.getToolCalls() == null || message.getToolCalls().isEmpty()) {
                if (message.getReasoningContent() != null)
                    task.setLiveTextTurn(JSON.convertValue(
                            live, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}));
                return;
            }
            var stored = (com.fasterxml.jackson.databind.node.ObjectNode) live.deepCopy();
            stored.remove(java.util.List.of("reasoningContent", "thinkingBlocks", "responseItems", "content", "parts"));
            String snapshot = JSON.createObjectNode().set(KEY, stored).toString();
            if (snapshot.length() > 200_000)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.text_tool_result_support.2"));
            if (!snapshot.equals(MediaTaskPayloadSanitizer.sanitizeForStorage(snapshot)))
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.text_tool_result_support.3"));
            task.setLiveTextTurn(JSON.convertValue(
                    live, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}));
            task.setResponseJson(snapshot);
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.text_tool_result_support.4"));
        }
    }

    public static TextMessageItem read(RightHandMediaTask task) {
        if (!"TEXT".equals(task.getMediaType()) || !"SUCCEEDED".equals(task.getStatus())) return null;
        try {
            if (task.getLiveTextTurn() != null) return JSON.convertValue(task.getLiveTextTurn(), TextMessageItem.class);
            if (task.getResponseJson() == null) return null;
            var root = JSON.readTree(task.getResponseJson());
            if (!root.path(KEY).isObject()) return null;
            TextMessageItem message = JSON.treeToValue(root.path(KEY), TextMessageItem.class);
            message.setContent(task.getResultText());
            return message;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static TextMessageItem readNative(RightHandMediaTask task) {
        if (task == null || !"TEXT".equals(task.getMediaType()) || !"SUCCEEDED".equals(task.getStatus()))
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.text_tool_result_support.5"));
        try {
            TextMessageItem live = null;
            if (task.getLiveTextTurn() != null) {
                live = JSON.convertValue(task.getLiveTextTurn(), TextMessageItem.class);
                if (live == null || !"assistant".equals(live.getRole()))
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.text_tool_result_support.6"));
            }

            TextMessageItem archived =
                    StrUtil.isBlank(task.getResponseJson()) ? null : readArchivedToolMessage(task.getResponseJson());
            boolean liveHasTools = live != null
                    && live.getToolCalls() != null
                    && !live.getToolCalls().isEmpty();
            if (live != null && !liveHasTools) {
                if (archived != null)
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.text_tool_result_support.6"));
                return null;
            }
            if (liveHasTools
                    && (archived == null
                            || !JSON.valueToTree(live.getToolCalls())
                                    .equals(JSON.valueToTree(archived.getToolCalls()))))
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.text_tool_result_support.6"));

            TextMessageItem message = liveHasTools ? live : archived;
            if (message == null) return null;
            message.setContent(task.getResultText());
            return message;
        } catch (ServiceException invalid) {
            throw invalid;
        } catch (Exception invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.text_tool_result_support.6"));
        }
    }

    private static TextMessageItem readArchivedToolMessage(String value) throws Exception {
        var root = JSON.readTree(value);
        if (root == null || root.size() != 1 || !root.path(KEY).isObject())
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.text_tool_result_support.6"));
        TextMessageItem message = JSON.treeToValue(root.path(KEY), TextMessageItem.class);
        if (message == null
                || !"assistant".equals(message.getRole())
                || message.getToolCalls() == null
                || message.getToolCalls().isEmpty())
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.text_tool_result_support.6"));
        return message;
    }

    public static String compactSnapshot(String value) {
        if (value == null || value.length() > 200_000) return "";
        try {
            var root = JSON.readTree(value);
            if (root == null || root.size() != 1 || !root.path(KEY).isObject()) return "";
            TextMessageItem message = JSON.treeToValue(root.path(KEY), TextMessageItem.class);
            if (!"assistant".equals(message.getRole())
                    || message.getToolCalls() == null
                    || message.getToolCalls().isEmpty()) return "";
            RightHandMediaTask compact = new RightHandMediaTask();
            capture(compact, message);
            return compact.getResponseJson();
        } catch (Exception ignored) {
            return "";
        }
    }
}
