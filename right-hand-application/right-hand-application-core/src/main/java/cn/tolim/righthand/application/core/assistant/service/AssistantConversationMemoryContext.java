package cn.tolim.righthand.application.core.assistant.service;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantMessage;
import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.assistant.mapper.RightHandAssistantMessageMapper;
import cn.tolim.righthand.application.core.context.ConversationContextMemoryStore;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeInputRequest;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeInputRequestMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AssistantConversationMemoryContext {
    @org.springframework.beans.factory.annotation.Value("${conversation.context.paid-preparation-enabled:false}")
    private boolean paidPreparationEnabled;

    private final ConversationContextMemoryStore memory;
    private final RightHandAssistantMessageMapper messages;
    private final RightHandRuntimeInputRequestMapper inputs;

    @jakarta.annotation.Resource
    private cn.tolim.righthand.application.core.context.ConversationMemoryPreparationService preparedContexts;

    @jakarta.annotation.Resource
    private cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentToolRefMapper preparationToolRefs;

    @jakarta.annotation.Resource
    private AssistantParentObservationContext parentObservations;

    public JSONObject freeze(RightHandAssistantSession session, RightHandRuntimeRun run) {
        if (session == null
                || run == null
                || run.getUserId() == null
                || !Objects.equals(session.getUserId(), run.getUserId())
                || !Objects.equals(session.getId(), run.getSessionId())
                || !Objects.equals(session.getActiveRuntimeRunId(), run.getId())
                || !"0".equals(session.getDelFlag())
                || !"0".equals(run.getDelFlag())) throw new ServiceException("CONVERSATION_MEMORY_SCOPE_INVALID");
        RightHandAssistantMessage turn = messages
                .selectList(new LambdaQueryWrapper<RightHandAssistantMessage>()
                        .eq(RightHandAssistantMessage::getId, run.getTurnId())
                        .eq(RightHandAssistantMessage::getSessionId, session.getId())
                        .eq(RightHandAssistantMessage::getRuntimeRunId, run.getId())
                        .eq(RightHandAssistantMessage::getRole, "USER")
                        .eq(RightHandAssistantMessage::getStatus, "PERSISTED")
                        .eq(RightHandAssistantMessage::getDelFlag, "0")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (turn == null || turn.getSeqNo() == null) throw new ServiceException("CONVERSATION_MEMORY_NOT_READY");
        var scope = new ConversationContextMemoryStore.Key(
                run.getUserId(), "ASSISTANT_SESSION", String.valueOf(session.getId()));
        JSONObject prepared =
                preparationEnabled(run) ? preparedContexts.loadReadyContext(scope, turn.getSeqNo()) : null;
        JSONArray historical = new JSONArray();
        if (prepared == null) {
            var stored = memory.load(scope);
            if (stored == null) throw new ServiceException("CONVERSATION_MEMORY_NOT_READY");
            JSONObject document = JSON.parseObject(stored.memoryJson());
            if (!Objects.equals(document.getLong("sourceRevision"), turn.getSeqNo())
                    || !(document.get("keySources") instanceof JSONArray keySources))
                throw new ServiceException("CONVERSATION_MEMORY_SOURCE_CHANGED");
            for (Object raw : keySources) {
                if (!(raw instanceof JSONObject source)
                        || source.getString("text") == null
                        || !Set.of("USER", "CONFIRMED_INPUT").contains(source.getString("kind"))
                        || !Objects.equals(
                                SecureUtil.sha256(source.getString("text")), source.getString("contentHash")))
                    throw new ServiceException("CONVERSATION_MEMORY_SOURCE_INVALID");
                if (!source.getString("text").isBlank()) historical.add(source.getString("text"));
            }
        } else cn.tolim.righthand.application.core.context.PreparedConversationContextContract.require(prepared);
        JSONArray accepted = new JSONArray();
        var rounds = inputs.selectList(new LambdaQueryWrapper<RightHandRuntimeInputRequest>()
                .eq(RightHandRuntimeInputRequest::getRunId, run.getId())
                .eq(RightHandRuntimeInputRequest::getStatus, "SUBMITTED")
                .eq(RightHandRuntimeInputRequest::getContextDigest, run.getContextDigest())
                .apply("del_flag = {0}", "0")
                .orderByAsc(RightHandRuntimeInputRequest::getRoundNo)
                .last("LIMIT 51"));
        if (rounds.size() > 50) throw new ServiceException("CONVERSATION_MEMORY_INPUT_LIMIT");
        for (RightHandRuntimeInputRequest round : rounds) {
            if (round.getQuestionBundleJson() == null
                    || round.getAcceptedAnswersJson() == null
                    || !Objects.equals(SecureUtil.sha256(round.getQuestionBundleJson()), round.getSchemaDigest())
                    || !Objects.equals(
                            SecureUtil.sha256(round.getAcceptedAnswersJson() + ":" + round.getSchemaDigest() + ":"
                                    + round.getContextDigest()),
                            round.getAcceptedDigest())) throw new ServiceException("CONVERSATION_MEMORY_INPUT_CHANGED");
            JSONObject exact = new JSONObject();
            exact.put("sourceInputRequestId", String.valueOf(round.getId()));
            exact.put("questions", JSON.parse(round.getQuestionBundleJson()));
            exact.put("acceptedAnswers", JSON.parse(round.getAcceptedAnswersJson()));
            accepted.add(exact.toJSONString());
        }
        JSONObject result = new JSONObject();
        result.put("historicalRequests", historical);
        result.put("acceptedInputs", accepted);
        if (prepared != null) result.put("preparedContext", prepared);
        JSONObject observations = parentObservations.freeze(run);
        if (observations != null) result.put("parentObservations", observations);
        return result;
    }

    private boolean preparationEnabled(RightHandRuntimeRun run) {
        if (!paidPreparationEnabled
                || run.getVersionId() == null
                || preparationToolRefs == null
                || preparedContexts == null) return false;
        var descriptor =
                cn.tolim.righthand.application.core.runtime.tool.ContextPreparationRuntimeToolProvider.descriptor();
        return preparationToolRefs.selectCount(new LambdaQueryWrapper<
                                cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentToolRef>()
                        .eq(
                                cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentToolRef
                                        ::getAgentVersionId,
                                run.getVersionId())
                        .eq(
                                cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentToolRef
                                        ::getToolCode,
                                descriptor.code())
                        .eq(
                                cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentToolRef
                                        ::getContractVersion,
                                descriptor.contractVersion())
                        .eq(
                                cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentToolRef
                                        ::getSchemaDigest,
                                descriptor.schemaDigest()))
                > 0;
    }
}
