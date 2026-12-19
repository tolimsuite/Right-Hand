package cn.tolim.righthand.application.core.skill.executor;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.skill.AssistantSkillBillingBridge;
import cn.tolim.righthand.application.core.assistant.skill.AssistantSkillBudgetIdentity;
import cn.tolim.righthand.application.core.media.admission.MediaSubmissionNotEnteredException;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.StructuredOutputSupport;
import cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaTextStreamSink;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PromptSkillExecutor implements SkillExecutor {

    private static final String BIZ_TASK_TYPE = "SKILL_RUNTIME_STEP";
    private final IMediaGenerationService mediaGenerationService;
    private final AssistantSkillBillingBridge assistantSkillBillingBridge;

    @Override
    public String executorType() {
        return "PROMPT";
    }

    @Override
    public void execute(SkillExecutionContext context, SkillExecutionCallbacks callbacks) {
        RightHandRequestBuilder builder = new RightHandRequestBuilder(context);
        MediaTextGenerateRequest request = builder.build();
        if (context.getAssistantBudgetEnvelope() != null) {
            request = assistantSkillBillingBridge.quoteReserveAndAttach(context, request);
        } else if (context.getRun() != null
                && AssistantSkillBudgetIdentity.INVOKE_SOURCE.equals(
                        context.getRun().getInvokeSource())) {
            throw new ServiceException("Assistant Skill budget identity is required");
        }
        MediaTextStreamSink sink = new MediaTextStreamSink() {
            @Override
            public void onTaskPrepared(long taskId) {
                callbacks.onTaskPrepared(taskId);
            }

            @Override
            public void onDetached(long taskId) {
                callbacks.onDetached(taskId);
            }

            @Override
            public void onDelta(String content) {
                callbacks.onDelta(content);
            }

            @Override
            public void onProviderReasoningDelta(String content) {
                callbacks.onProviderReasoningDelta(content);
            }

            @Override
            public void onPublicReasoningSummaryDelta(String content) {
                callbacks.onPublicReasoningSummaryDelta(content);
            }

            @Override
            public void onDone(String fullText, String truncatedRawSnapshot) {
                callbacks.onDone(fullText);
            }

            @Override
            public void onFailed(String userMessage) {
                callbacks.onFailed(userMessage);
            }
        };
        try {
            if (Boolean.TRUE.equals(request.getStream())) {
                mediaGenerationService.generateTextStream(request, sink);
            } else {
                MediaTaskResponse task = mediaGenerationService.submitText(request, callbacks::onTaskPrepared);
                switch (task.getStatus()) {
                    case "SUCCEEDED" -> callbacks.onDone(task.getTextContent());
                    case "FAILED", "CANCELLED" -> callbacks.onFailed(task.getUserMessage());
                    default -> callbacks.onDetached(task.getTaskId());
                }
            }
        } catch (MediaSubmissionNotEnteredException notEntered) {
            boolean released;
            try {
                released = assistantSkillBillingBridge.releaseNotEntered(context, notEntered);
            } catch (RuntimeException releaseUnknown) {
                notEntered.addSuppressed(releaseUnknown);
                throw notEntered;
            }
            if (released) callbacks.onFailed(notEntered.getEvidenceCode());
        }
    }

    private static class RightHandRequestBuilder {
        private final SkillExecutionContext context;

        RightHandRequestBuilder(SkillExecutionContext context) {
            this.context = context;
        }

        MediaTextGenerateRequest build() {
            boolean routing = "ROUTING".equals(context.getResponseMode());
            boolean preparingContext = "CONTEXT_PREPARATION".equals(context.getResponseMode());
            boolean structuredOutput = routing
                    || preparingContext
                    || "METHOD_JSON".equals(context.getResponseMode())
                    || structuredOutputEnabled(context.getSkill());
            boolean reasoningEnabled = !routing
                    && !preparingContext
                    && Boolean.TRUE.equals(context.getRun().getEffectiveReasoningEnabled());
            Integer reasoningBudgetTokens = context.getRun().getReasoningBudgetTokens();
            MediaTextGenerateRequest request = new MediaTextGenerateRequest();
            request.setModelName(context.getSkill().getModelCode());
            request.setStrictModelSelection(true);
            boolean stream = routing || preparingContext || streamEnabled(context.getSkill());
            request.setStream(stream);
            request.setRequireNativeNonStream(!stream);
            request.setReasoningEnabled(reasoningEnabled);
            request.setReasoningLevel(reasoningEnabled ? context.getRun().getEffectiveReasoningLevel() : null);
            request.setReasoningBudgetTokens(
                    reasoningEnabled && reasoningBudgetTokens != null && reasoningBudgetTokens > 0
                            ? reasoningBudgetTokens
                            : null);
            request.setIncludeReasoning(
                    reasoningEnabled && Boolean.TRUE.equals(context.getRun().getShowReasoning()));
            request.setMessages(
                    structuredOutput
                                    && !routing
                                    && !preparingContext
                                    && !"METHOD_JSON".equals(context.getResponseMode())
                            ? withJsonOutputInstructions()
                            : context.getMessages());
            request.setBizTaskType(context.getBizTaskType() == null ? BIZ_TASK_TYPE : context.getBizTaskType());
            request.setBizTaskId(context.getRun().getId());
            request.setBillingExempt(context.getAssistantBudgetEnvelope() == null
                    && context.getCallIdentity() != null
                    && context.getCallIdentity().startsWith("step=format-repair,"));
            request.setUserId(context.getRun().getUserId());
            request.setProjectId(context.getProjectId());
            request.setEpisodeId(context.getEpisodeId());
            request.setCallId(
                    context.getLogicalCallKey() != null
                            ? context.getLogicalCallKey()
                            : SecureUtil.sha256(
                                    "skill-runtime|" + context.getRun().getId() + "|main|0"));
            request.setCallIdentity(context.getCallIdentity());
            request.setTaskPromptDigest(
                    request.getBizTaskType() + ":" + context.getRun().getId());
            Map<String, Object> options = new LinkedHashMap<>();
            options.put(StructuredOutputSupport.ENABLED_KEY, structuredOutput);
            if ("METHOD_JSON".equals(context.getResponseMode()) && context.getResponseSchemaJson() != null)
                options.put(
                        StructuredOutputSupport.NATIVE_SCHEMA_KEY, JSON.parseObject(context.getResponseSchemaJson()));
            if (context.getSkill().getMaxOutputTokens() != null) {
                options.put(
                        TextReasoningOptionsResolver.MAX_OUTPUT_TOKENS_KEY,
                        routing
                                ? Math.min(context.getSkill().getMaxOutputTokens(), 2048)
                                : context.getSkill().getMaxOutputTokens());
            }
            request.setOptions(options);
            return request;
        }

        private java.util.List<MediaTextGenerateRequest.TextMessageItem> withJsonOutputInstructions() {
            var messages = new java.util.ArrayList<>(context.getMessages());
            MediaTextGenerateRequest.TextMessageItem instruction = new MediaTextGenerateRequest.TextMessageItem();
            instruction.setRole("system");
            String schema = context.getSkill().getOutputSchemaJson();
            instruction.setContent("只输出一个合法 JSON 对象，不要添加 Markdown 或解释。"
                    + (schema == null || "{}".equals(schema) ? "" : "\n输出字段规则：" + schema));
            messages.add(0, instruction);
            return messages;
        }

        private boolean streamEnabled(RightHandSkill skill) {
            try {
                JSONObject definition = JSON.parseObject(skill.getDefinitionJson());
                return definition == null || !Boolean.FALSE.equals(definition.getBoolean("stream"));
            } catch (RuntimeException ignored) {
                return true;
            }
        }

        private boolean structuredOutputEnabled(RightHandSkill skill) {
            if (skill == null
                    || skill.getDefinitionJson() == null
                    || skill.getDefinitionJson().isBlank()) {
                return false;
            }
            try {
                JSONObject definition = JSON.parseObject(skill.getDefinitionJson());
                return Boolean.TRUE.equals(definition.getBoolean("structuredOutputEnabled"));
            } catch (RuntimeException ignored) {
                return false;
            }
        }
    }
}
