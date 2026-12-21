package cn.tolim.righthand.application.core.generation.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasObject;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasResource;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.TaskBinding;
import cn.tolim.righthand.application.core.canvas.mapper.CanvasMapper;
import cn.tolim.righthand.application.core.canvas.service.CanvasPlainText;
import cn.tolim.righthand.application.core.canvas.service.CanvasResourceService;
import cn.tolim.righthand.application.core.generation.domain.RightHandChatMessage;
import cn.tolim.righthand.application.core.generation.domain.RightHandChatMessagePart;
import cn.tolim.righthand.application.core.generation.domain.RightHandChatSession;
import cn.tolim.righthand.application.core.generation.dto.GenerationRequests;
import cn.tolim.righthand.application.core.generation.mapper.RightHandChatMessageMapper;
import cn.tolim.righthand.application.core.generation.mapper.RightHandChatMessagePartMapper;
import cn.tolim.righthand.application.core.generation.mapper.RightHandChatSessionMapper;
import cn.tolim.righthand.application.core.generation.service.GenerationConversationStore;
import cn.tolim.righthand.application.core.generation.service.GenerationResourceResolver;
import cn.tolim.righthand.application.core.generation.vo.GenerationHistoryResponse;
import cn.tolim.righthand.application.core.generation.vo.GenerationSessionPage;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.communal.integration.json.JsonSafeId;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GenerationConversationStoreImpl implements GenerationConversationStore {
    private static final int HISTORY_LIMIT = 50;
    private static final int PAGE_LIMIT = 100;
    private final RightHandChatSessionMapper sessionMapper;
    private final RightHandChatMessageMapper messageMapper;
    private final RightHandChatMessagePartMapper partMapper;
    private final GenerationResourceResolver resourceResolver;
    private final CanvasMapper canvasMapper;
    private final CanvasResourceService canvasResourceService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SessionState open(
            GenerationRequests.Session input,
            Long userId,
            Long workspaceId,
            Long projectId,
            Long episodeId,
            String createKey,
            String nodeObjectId) {
        if (input == null) return SessionState.disabled(workspaceId, projectId, episodeId);
        long expectedProject = zero(projectId);
        long expectedEpisode = zero(episodeId);
        RightHandChatSession session;
        if (input.getSessionId() == null) {
            if (StrUtil.isBlank(createKey))
                throw new ServiceException(Messages.get(
                        "error.application_core.generation.service.impl.generation_conversation_store_impl.1"));
            session = findCreatedSession(userId, createKey);
            if (session == null) {
                RightHandChatSession created = new RightHandChatSession();
                created.setUserId(userId);
                created.setSkillId(null);
                created.setProjectId(expectedProject);
                created.setEpisodeId(expectedEpisode);
                created.setWorkspaceId(workspaceId);
                created.setNodeObjectId(nodeObjectId);
                created.setSessionType("GENERATION");
                created.setClientSessionId(createKey);
                created.setTitle(StrUtil.blankToDefault(
                                input.getTitle(),
                                Messages.get(
                                        "error.application_core.generation.service.impl.generation_conversation_store_impl.18"))
                        .trim());
                created.setBaseInputJson("{}");
                created.setReasoningEnabled(false);
                created.setShowReasoning(false);
                created.setLastMessageSeq(0L);
                created.setFavorite(false);
                created.setStatus("ACTIVE");
                created.setLastActiveTime(new Date());
                created.setDelFlag("0");
                fillCreate(created, userId);
                try {
                    if (sessionMapper.insert(created) != 1)
                        throw new ServiceException(Messages.get(
                                "error.application_core.generation.service.impl.generation_conversation_store_impl.2"));
                    session = created;
                } catch (DuplicateKeyException duplicate) {
                    session = findCreatedSession(userId, createKey);
                    if (session == null)
                        throw new ServiceException(Messages.get(
                                "error.application_core.generation.service.impl.generation_conversation_store_impl.3"));
                }
            }
        } else {
            session = findGenerationSession(input.getSessionId(), userId);
        }
        requireScope(session, workspaceId, projectId, episodeId, nodeObjectId);
        Long storedProjectId = zero(session.getProjectId()) == 0L ? null : session.getProjectId();
        Long storedEpisodeId = zero(session.getEpisodeId()) == 0L ? null : session.getEpisodeId();
        resourceResolver.resolveProjectScope(session.getWorkspaceId(), storedProjectId, storedEpisodeId, userId);
        return new SessionState(
                session.getId(),
                session.getWorkspaceId(),
                storedProjectId,
                storedEpisodeId,
                loadHistory(session, userId));
    }

    @Override
    public SessionState preview(
            GenerationRequests.Session input, Long userId, Long workspaceId, Long projectId, Long episodeId) {
        if (input == null || input.getSessionId() == null) {
            return SessionState.disabled(workspaceId, projectId, episodeId);
        }
        RightHandChatSession session = findGenerationSession(input.getSessionId(), userId);
        requirePreviewScope(session, workspaceId, projectId, episodeId);
        Long storedProjectId = zero(session.getProjectId()) == 0L ? null : session.getProjectId();
        Long storedEpisodeId = zero(session.getEpisodeId()) == 0L ? null : session.getEpisodeId();
        resourceResolver.resolveProjectScope(session.getWorkspaceId(), storedProjectId, storedEpisodeId, userId);
        return new SessionState(
                session.getId(),
                session.getWorkspaceId(),
                storedProjectId,
                storedEpisodeId,
                loadHistory(session, userId));
    }

    @Override
    public ExistingTurn findExisting(SessionState state, String clientRequestId, String requestHash) {
        if (state == null || !state.enabled()) return null;
        RightHandChatMessage first = messageMapper
                .selectList(Wrappers.<RightHandChatMessage>lambdaQuery()
                        .select(RightHandChatMessage::getSeqNo, RightHandChatMessage::getRequestHash)
                        .eq(RightHandChatMessage::getSessionId, state.sessionId())
                        .eq(RightHandChatMessage::getClientMessageId, clientRequestId)
                        .eq(RightHandChatMessage::getDelFlag, "0")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (first == null) return null;
        if (!Objects.equals(first.getRequestHash(), requestHash)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.4"));
        }
        RightHandChatMessage assistant = messageMapper
                .selectList(Wrappers.<RightHandChatMessage>lambdaQuery()
                        .select(RightHandChatMessage::getId, RightHandChatMessage::getMediaTaskId)
                        .eq(RightHandChatMessage::getSessionId, state.sessionId())
                        .gt(RightHandChatMessage::getSeqNo, first.getSeqNo())
                        .eq(RightHandChatMessage::getRole, "ASSISTANT")
                        .isNotNull(RightHandChatMessage::getMediaTaskId)
                        .eq(RightHandChatMessage::getDelFlag, "0")
                        .orderByAsc(RightHandChatMessage::getSeqNo)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return assistant == null ? null : new ExistingTurn(assistant.getId(), assistant.getMediaTaskId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Turn record(
            SessionState state,
            String clientRequestId,
            String requestHash,
            List<StoredMessage> inputMessages,
            String mediaType,
            MediaTaskResponse task) {
        if (state == null || !state.enabled()) return Turn.disabled();
        if (CollectionUtil.isEmpty(inputMessages))
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.5"));
        if (inputMessages.size() > 20
                || inputMessages.stream()
                                .mapToInt(message -> message.parts() == null
                                        ? 0
                                        : message.parts().size())
                                .sum()
                        > 256) {
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.6"));
        }
        RightHandChatSession locked = sessionMapper
                .selectList(Wrappers.<RightHandChatSession>lambdaQuery()
                        .select(
                                RightHandChatSession::getId,
                                RightHandChatSession::getUserId,
                                RightHandChatSession::getLastMessageSeq)
                        .eq(RightHandChatSession::getId, state.sessionId())
                        .eq(RightHandChatSession::getSessionType, "GENERATION")
                        .eq(RightHandChatSession::getDelFlag, "0")
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (locked == null)
            throw new ServiceException(
                    Messages.get("error.application_core.assistant.service.assistant_command_recovery_service.2"));
        ExistingTurn existing = findExisting(state, clientRequestId, requestHash);
        if (existing != null) return new Turn(null, existing.assistantMessageId());

        long seq = locked.getLastMessageSeq() == null ? 0L : locked.getLastMessageSeq();
        Long firstMessageId = null;
        for (int i = 0; i < inputMessages.size(); i++) {
            StoredMessage input = inputMessages.get(i);
            RightHandChatMessage message = message(
                    state.sessionId(),
                    ++seq,
                    StrUtil.blankToDefault(input.role(), "user").toUpperCase(),
                    "SUCCEEDED",
                    "TEXT",
                    null,
                    i == 0 ? clientRequestId : null,
                    i == 0 ? requestHash : null,
                    input.content(),
                    null,
                    input.toolCallId(),
                    locked.getUserId());
            messageMapper.insert(message);
            if (firstMessageId == null) firstMessageId = message.getId();
            insertInputParts(message, input, locked.getUserId());
        }
        RightHandChatMessage assistant = message(
                state.sessionId(),
                ++seq,
                "ASSISTANT",
                task == null ? "PROCESSING" : task.getStatus(),
                mediaType,
                task == null ? null : task.getTaskId(),
                null,
                null,
                task == null ? null : resultContent(task),
                task == null ? null : task.getModelName(),
                null,
                locked.getUserId());
        try {
            messageMapper.insert(assistant);
        } catch (DuplicateKeyException duplicate) {
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.7"));
        }
        if (task != null && StrUtil.isNotBlank(resultContent(task))) {
            insertResultPart(assistant, mediaType, resultContent(task), resultUrl(task), locked.getUserId());
        }
        Date now = new Date();
        sessionMapper.update(
                null,
                Wrappers.<RightHandChatSession>lambdaUpdate()
                        .eq(RightHandChatSession::getId, state.sessionId())
                        .set(RightHandChatSession::getLastMessageSeq, seq)
                        .set(RightHandChatSession::getLastActiveTime, now)
                        .set(RightHandChatSession::getUpdateBy, Long.toString(locked.getUserId()))
                        .set(RightHandChatSession::getUpdateTime, now));
        return new Turn(firstMessageId, assistant.getId());
    }

    @Override
    public GenerationHistoryResponse history(Long sessionId, Long beforeSeq, Integer requestedLimit, Long userId) {
        RightHandChatSession session = findGenerationSession(sessionId, userId);
        resourceResolver.resolveProjectScope(
                session.getWorkspaceId(),
                zero(session.getProjectId()) == 0L ? null : session.getProjectId(),
                zero(session.getEpisodeId()) == 0L ? null : session.getEpisodeId(),
                userId);
        int limit = requestedLimit == null ? 20 : requestedLimit;
        if (limit < 1 || limit > PAGE_LIMIT)
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.8"));
        var query = Wrappers.<RightHandChatMessage>lambdaQuery()
                .select(
                        RightHandChatMessage::getId,
                        RightHandChatMessage::getSeqNo,
                        RightHandChatMessage::getRole,
                        RightHandChatMessage::getStatus,
                        RightHandChatMessage::getMediaType,
                        RightHandChatMessage::getModelCode,
                        RightHandChatMessage::getContentText,
                        RightHandChatMessage::getToolCallId,
                        RightHandChatMessage::getErrorMessage,
                        RightHandChatMessage::getMediaTaskId)
                .eq(RightHandChatMessage::getSessionId, session.getId())
                .eq(RightHandChatMessage::getDelFlag, "0")
                .lt(beforeSeq != null, RightHandChatMessage::getSeqNo, beforeSeq)
                .orderByDesc(RightHandChatMessage::getSeqNo)
                .last("LIMIT " + (limit + 1));
        List<RightHandChatMessage> rows = messageMapper.selectList(query);
        boolean hasMore = rows.size() > limit;
        if (hasMore) rows = new ArrayList<>(rows.subList(0, limit));
        Collections.reverse(rows);
        Map<Long, List<RightHandChatMessagePart>> parts = loadParts(rows);
        reauthorizeParts(session, parts, userId);
        List<GenerationHistoryResponse.Message> items = new ArrayList<>(rows.size());
        for (RightHandChatMessage row : rows) {
            List<RightHandChatMessagePart> messageParts = parts.getOrDefault(row.getId(), List.of());
            GenerationHistoryResponse.Message view = historyMessage(row, messageParts);
            if (session.getNodeObjectId() != null
                    && "ASSISTANT".equals(row.getRole())
                    && "TEXT".equals(row.getMediaType())) {
                String completeText = messageParts.stream()
                        .filter(part -> "RESULT".equals(part.getResourceRole()) && "TEXT".equals(part.getPartType()))
                        .map(RightHandChatMessagePart::getTextContent)
                        .filter(Objects::nonNull)
                        .findFirst()
                        .orElse(row.getContentText());
                TaskBinding binding =
                        row.getMediaTaskId() == null ? null : canvasMapper.selectTaskBinding(row.getMediaTaskId());
                String format = binding != null
                                && Objects.equals(binding.getWorkspaceId(), session.getWorkspaceId())
                                && Objects.equals(binding.getObjectId(), session.getNodeObjectId())
                        ? binding.getResultFormat()
                        : "TEXT";
                if (completeText != null) {
                    String plain = CanvasPlainText.normalize(completeText, format);
                    view.setContent(plain);
                    if (view.getParts() != null)
                        view.getParts().stream()
                                .filter(part ->
                                        "RESULT".equals(part.getResourceRole()) && "TEXT".equals(part.getType()))
                                .forEach(part -> part.setText(plain));
                }
            }
            items.add(view);
        }
        Long nextCursor = hasMore && !rows.isEmpty() ? rows.get(0).getSeqNo() : null;
        return GenerationHistoryResponse.builder()
                .sessionId(JsonSafeId.value(session.getId()))
                .workspaceId(JsonSafeId.value(session.getWorkspaceId()))
                .nodeObjectId(session.getNodeObjectId())
                .projectId(JsonSafeId.value(zero(session.getProjectId()) == 0L ? null : session.getProjectId()))
                .episodeId(JsonSafeId.value(zero(session.getEpisodeId()) == 0L ? null : session.getEpisodeId()))
                .title(session.getTitle())
                .items(items)
                .nextCursor(JsonSafeId.value(nextCursor))
                .hasMore(hasMore)
                .build();
    }

    @Override
    public GenerationSessionPage sessions(Integer requestedPageNum, Integer requestedPageSize, Long userId) {
        return sessionPage(null, null, requestedPageNum, requestedPageSize, userId);
    }

    @Override
    public GenerationSessionPage nodeSessions(
            Long workspaceId, String nodeObjectId, Integer requestedPageNum, Integer requestedPageSize, Long userId) {
        resourceResolver.resolveProjectScope(workspaceId, null, null, userId);
        CanvasObject node = canvasMapper.selectCanvasObject(workspaceId, nodeObjectId);
        if (node == null || node.getDeleted() == 1 || !"NODE".equals(node.getObjectType())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.9"));
        }
        return sessionPage(workspaceId, nodeObjectId, requestedPageNum, requestedPageSize, userId);
    }

    private GenerationSessionPage sessionPage(
            Long workspaceId, String nodeObjectId, Integer requestedPageNum, Integer requestedPageSize, Long userId) {
        int pageNum = requestedPageNum == null ? 1 : requestedPageNum;
        int pageSize = requestedPageSize == null ? 20 : requestedPageSize;
        if (pageNum < 1 || pageSize < 1 || pageSize > 100)
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.10"));
        Page<RightHandChatSession> page = sessionMapper.selectPage(
                new Page<>(pageNum, pageSize),
                Wrappers.<RightHandChatSession>lambdaQuery()
                        .select(
                                RightHandChatSession::getId,
                                RightHandChatSession::getWorkspaceId,
                                RightHandChatSession::getNodeObjectId,
                                RightHandChatSession::getProjectId,
                                RightHandChatSession::getEpisodeId,
                                RightHandChatSession::getTitle,
                                RightHandChatSession::getLastMessageSeq,
                                RightHandChatSession::getLastActiveTime)
                        .eq(RightHandChatSession::getUserId, userId)
                        .eq(workspaceId != null, RightHandChatSession::getWorkspaceId, workspaceId)
                        .eq(nodeObjectId != null, RightHandChatSession::getNodeObjectId, nodeObjectId)
                        .eq(RightHandChatSession::getSessionType, "GENERATION")
                        .eq(RightHandChatSession::getStatus, "ACTIVE")
                        .eq(RightHandChatSession::getDelFlag, "0")
                        .orderByDesc(RightHandChatSession::getLastActiveTime, RightHandChatSession::getId));
        List<GenerationSessionPage.Item> items = page.getRecords().stream()
                .map(session -> GenerationSessionPage.Item.builder()
                        .sessionId(JsonSafeId.value(session.getId()))
                        .workspaceId(JsonSafeId.value(session.getWorkspaceId()))
                        .nodeObjectId(session.getNodeObjectId())
                        .projectId(JsonSafeId.value(zero(session.getProjectId()) == 0L ? null : session.getProjectId()))
                        .episodeId(JsonSafeId.value(zero(session.getEpisodeId()) == 0L ? null : session.getEpisodeId()))
                        .title(session.getTitle())
                        .lastMessageSeq(JsonSafeId.value(session.getLastMessageSeq()))
                        .lastActiveTime(session.getLastActiveTime())
                        .build())
                .toList();
        return GenerationSessionPage.builder()
                .items(items)
                .total(page.getTotal())
                .pageNum(pageNum)
                .pageSize(pageSize)
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void complete(Long mediaTaskId, String content, String errorMessage) {
        complete(
                mediaTaskId,
                "TEXT",
                StrUtil.isBlank(errorMessage) ? "SUCCEEDED" : "FAILED",
                content,
                null,
                errorMessage);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void complete(MediaTaskResponse task) {
        if (task == null || task.getTaskId() == null) return;
        String content = "TEXT".equals(task.getMediaType()) ? task.getTextContent() : resultUrl(task);
        complete(
                task.getTaskId(),
                task.getMediaType(),
                task.getStatus(),
                content,
                "TEXT".equals(task.getMediaType()) ? null : resultUrl(task),
                task.getErrorMessage());
    }

    @Override
    public Long activeTaskId(Long sessionId) {
        if (sessionId == null) return null;
        RightHandChatMessage message = messageMapper
                .selectList(Wrappers.<RightHandChatMessage>lambdaQuery()
                        .select(RightHandChatMessage::getMediaTaskId)
                        .eq(RightHandChatMessage::getSessionId, sessionId)
                        .eq(RightHandChatMessage::getRole, "ASSISTANT")
                        .isNotNull(RightHandChatMessage::getMediaTaskId)
                        .notIn(RightHandChatMessage::getStatus, "SUCCEEDED", "FAILED", "CANCELLED")
                        .eq(RightHandChatMessage::getDelFlag, "0")
                        .orderByDesc(RightHandChatMessage::getSeqNo)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return message == null ? null : message.getMediaTaskId();
    }

    @Override
    public List<Long> pendingTaskIds(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return messageMapper.selectConversationReconcileTaskIds(safeLimit);
    }

    private void complete(
            Long mediaTaskId,
            String mediaType,
            String status,
            String content,
            String resourceUrl,
            String errorMessage) {
        if (mediaTaskId == null) return;
        List<RightHandChatMessage> messages = messageMapper.selectList(Wrappers.<RightHandChatMessage>lambdaQuery()
                .select(
                        RightHandChatMessage::getId,
                        RightHandChatMessage::getMediaType,
                        RightHandChatMessage::getCreateBy)
                .eq(RightHandChatMessage::getMediaTaskId, mediaTaskId)
                .eq(RightHandChatMessage::getRole, "ASSISTANT")
                .eq(RightHandChatMessage::getDelFlag, "0")
                .last("FOR UPDATE"));
        if (messages.isEmpty()) return;
        for (RightHandChatMessage message : messages) {
            completeMessage(message, mediaType, status, content, resourceUrl, errorMessage);
        }
    }

    private void completeMessage(
            RightHandChatMessage message,
            String mediaType,
            String status,
            String content,
            String resourceUrl,
            String errorMessage) {
        boolean success = "SUCCEEDED".equals(status);
        messageMapper.update(
                null,
                Wrappers.<RightHandChatMessage>lambdaUpdate()
                        .eq(RightHandChatMessage::getId, message.getId())
                        .set(RightHandChatMessage::getStatus, status)
                        .set(RightHandChatMessage::getContentText, limit(content, 1000))
                        .set(RightHandChatMessage::getErrorMessage, limit(errorMessage, 500))
                        .set(RightHandChatMessage::getUpdateBy, message.getCreateBy())
                        .set(RightHandChatMessage::getUpdateTime, new Date()));
        if (success && StrUtil.isNotBlank(content)) {
            long partCount = partMapper.selectCount(Wrappers.<RightHandChatMessagePart>lambdaQuery()
                    .eq(RightHandChatMessagePart::getMessageId, message.getId())
                    .eq(RightHandChatMessagePart::getDelFlag, "0"));
            if (partCount == 0) {
                insertResultPart(
                        message,
                        StrUtil.blankToDefault(mediaType, "TEXT"),
                        content,
                        resourceUrl,
                        parseUserId(message.getCreateBy()));
            } else if (!"TEXT".equals(mediaType) && StrUtil.isNotBlank(resourceUrl)) {
                partMapper.update(
                        null,
                        Wrappers.<RightHandChatMessagePart>lambdaUpdate()
                                .eq(RightHandChatMessagePart::getMessageId, message.getId())
                                .eq(RightHandChatMessagePart::getResourceRole, "RESULT")
                                .eq(RightHandChatMessagePart::getDelFlag, "0")
                                .set(RightHandChatMessagePart::getResourceUrl, resourceUrl)
                                .set(RightHandChatMessagePart::getUpdateBy, message.getCreateBy())
                                .set(RightHandChatMessagePart::getUpdateTime, new Date()));
            }
        }
    }

    private List<MediaTextGenerateRequest.TextMessageItem> loadHistory(RightHandChatSession session, Long userId) {
        List<RightHandChatMessage> rows = messageMapper.selectList(Wrappers.<RightHandChatMessage>lambdaQuery()
                .select(
                        RightHandChatMessage::getId,
                        RightHandChatMessage::getRole,
                        RightHandChatMessage::getContentText,
                        RightHandChatMessage::getToolCallId,
                        RightHandChatMessage::getSeqNo)
                .eq(RightHandChatMessage::getSessionId, session.getId())
                .eq(RightHandChatMessage::getStatus, "SUCCEEDED")
                .eq(RightHandChatMessage::getDelFlag, "0")
                .in(RightHandChatMessage::getRole, "USER", "ASSISTANT", "TOOL")
                .orderByDesc(RightHandChatMessage::getSeqNo)
                .last("LIMIT " + HISTORY_LIMIT));
        if (CollectionUtil.isEmpty(rows)) return List.of();
        Collections.reverse(rows);
        Map<Long, List<RightHandChatMessagePart>> parts = loadParts(rows);
        reauthorizeParts(session, parts, userId);
        List<MediaTextGenerateRequest.TextMessageItem> result = new ArrayList<>(rows.size());
        for (RightHandChatMessage row : rows) {
            List<RightHandChatMessagePart> messageParts = parts.getOrDefault(row.getId(), List.of());
            if (StrUtil.isBlank(row.getContentText()) && messageParts.isEmpty()) continue;
            MediaTextGenerateRequest.TextMessageItem item = new MediaTextGenerateRequest.TextMessageItem();
            item.setRole(row.getRole().toLowerCase());
            item.setToolCallId(row.getToolCallId());
            if (messageParts.isEmpty()) item.setContent(row.getContentText());
            else item.setParts(messageParts.stream().map(this::providerPart).toList());
            result.add(item);
        }
        return result;
    }

    private Map<Long, List<RightHandChatMessagePart>> loadParts(List<RightHandChatMessage> messages) {
        if (CollectionUtil.isEmpty(messages)) return Map.of();
        List<Long> ids = messages.stream().map(RightHandChatMessage::getId).toList();
        List<RightHandChatMessagePart> rows = partMapper.selectList(Wrappers.<RightHandChatMessagePart>lambdaQuery()
                .select(
                        RightHandChatMessagePart::getId, RightHandChatMessagePart::getMessageId,
                        RightHandChatMessagePart::getPartSeq, RightHandChatMessagePart::getPartType,
                        RightHandChatMessagePart::getTextContent, RightHandChatMessagePart::getResourceId,
                        RightHandChatMessagePart::getResourceRole, RightHandChatMessagePart::getResourceUrl,
                        RightHandChatMessagePart::getMimeType, RightHandChatMessagePart::getMetadataJson)
                .in(RightHandChatMessagePart::getMessageId, ids)
                .eq(RightHandChatMessagePart::getDelFlag, "0")
                .orderByAsc(RightHandChatMessagePart::getMessageId, RightHandChatMessagePart::getPartSeq));
        Map<Long, List<RightHandChatMessagePart>> result = new LinkedHashMap<>();
        for (RightHandChatMessagePart row : rows) {
            result.computeIfAbsent(row.getMessageId(), ignored -> new ArrayList<>())
                    .add(row);
        }
        return result;
    }

    private void reauthorizeParts(
            RightHandChatSession session, Map<Long, List<RightHandChatMessagePart>> parts, Long userId) {
        List<Long> resourceIds = parts.values().stream()
                .flatMap(List::stream)
                .map(RightHandChatMessagePart::getResourceId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (resourceIds.isEmpty()) return;
        if (session.getWorkspaceId() == null)
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.11"));
        List<CanvasResource> resources =
                canvasResourceService.requireResources(session.getWorkspaceId(), resourceIds, userId);
        Map<Long, CanvasResource> indexed = new LinkedHashMap<>();
        resources.forEach(resource -> indexed.put(resource.getId(), resource));
        for (List<RightHandChatMessagePart> messageParts : parts.values()) {
            for (RightHandChatMessagePart part : messageParts) {
                if (part.getResourceId() == null) continue;
                CanvasResource current = indexed.get(part.getResourceId());
                if (current == null)
                    throw new ServiceException(Messages.get(
                            "error.application_core.generation.service.impl.generation_conversation_store_impl.12"));
                part.setResourceUrl(current.getStorageUrl());
                if (current.getFileSize() != null) {
                    JSONObject currentMetadata = metadata(part.getMetadataJson());
                    currentMetadata.put("sizeBytes", current.getFileSize());
                    part.setMetadataJson(currentMetadata.toJSONString());
                }
            }
        }
    }

    private MediaTextGenerateRequest.TextContentPart providerPart(RightHandChatMessagePart source) {
        MediaTextGenerateRequest.TextContentPart target = new MediaTextGenerateRequest.TextContentPart();
        target.setType(source.getPartType().toLowerCase());
        target.setText(source.getTextContent());
        target.setUrl(source.getResourceUrl());
        target.setMimeType(source.getMimeType());
        JSONObject metadata = metadata(source.getMetadataJson());
        target.setDetail(metadata.getString("detail"));
        target.setMediaResolution(metadata.getString("mediaResolution"));
        target.setFps(metadata.getDouble("fps"));
        target.setDurationSeconds(metadata.getDouble("durationSeconds"));
        target.setSizeBytes(metadata.getLong("sizeBytes"));
        target.setPageCount(metadata.getInteger("pageCount"));
        target.setWidth(metadata.getInteger("width"));
        target.setHeight(metadata.getInteger("height"));
        return target;
    }

    private GenerationHistoryResponse.Message historyMessage(
            RightHandChatMessage source, List<RightHandChatMessagePart> parts) {
        return GenerationHistoryResponse.Message.builder()
                .messageId(JsonSafeId.value(source.getId()))
                .seqNo(JsonSafeId.value(source.getSeqNo()))
                .role(source.getRole())
                .status(source.getStatus())
                .mediaType(source.getMediaType())
                .modelCode(source.getModelCode())
                .content(source.getContentText())
                .toolCallId(source.getToolCallId())
                .errorMessage(source.getErrorMessage())
                .mediaTaskId(JsonSafeId.value(source.getMediaTaskId()))
                .parts(parts.stream().map(this::historyPart).toList())
                .build();
    }

    private GenerationHistoryResponse.Part historyPart(RightHandChatMessagePart source) {
        return GenerationHistoryResponse.Part.builder()
                .partId(JsonSafeId.value(source.getId()))
                .partSeq(source.getPartSeq())
                .type(source.getPartType())
                .text(source.getTextContent())
                .resourceId(JsonSafeId.value(source.getResourceId()))
                .resourceRole(source.getResourceRole())
                .resourceUrl(source.getResourceUrl())
                .mimeType(source.getMimeType())
                .metadata(metadata(source.getMetadataJson()))
                .build();
    }

    private RightHandChatSession findCreatedSession(Long userId, String createKey) {
        return sessionMapper
                .selectList(Wrappers.<RightHandChatSession>lambdaQuery()
                        .select(
                                RightHandChatSession::getId,
                                RightHandChatSession::getUserId,
                                RightHandChatSession::getProjectId,
                                RightHandChatSession::getEpisodeId,
                                RightHandChatSession::getWorkspaceId,
                                RightHandChatSession::getNodeObjectId,
                                RightHandChatSession::getSessionType,
                                RightHandChatSession::getTitle,
                                RightHandChatSession::getStatus,
                                RightHandChatSession::getDelFlag)
                        .eq(RightHandChatSession::getUserId, userId)
                        .eq(RightHandChatSession::getSessionType, "GENERATION")
                        .eq(RightHandChatSession::getClientSessionId, createKey)
                        .eq(RightHandChatSession::getDelFlag, "0")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private RightHandChatSession findGenerationSession(Long sessionId, Long userId) {
        RightHandChatSession session = sessionMapper.selectOne(Wrappers.<RightHandChatSession>lambdaQuery()
                .select(
                        RightHandChatSession::getId,
                        RightHandChatSession::getUserId,
                        RightHandChatSession::getProjectId,
                        RightHandChatSession::getEpisodeId,
                        RightHandChatSession::getWorkspaceId,
                        RightHandChatSession::getNodeObjectId,
                        RightHandChatSession::getSessionType,
                        RightHandChatSession::getTitle,
                        RightHandChatSession::getStatus,
                        RightHandChatSession::getDelFlag)
                .eq(RightHandChatSession::getId, sessionId)
                .eq(RightHandChatSession::getUserId, userId)
                .eq(RightHandChatSession::getSessionType, "GENERATION")
                .eq(RightHandChatSession::getDelFlag, "0"));
        if (session == null || !"ACTIVE".equals(session.getStatus()))
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.13"));
        return session;
    }

    private static void requireScope(
            RightHandChatSession session, Long workspaceId, Long projectId, Long episodeId, String nodeObjectId) {
        if (session == null || !"GENERATION".equals(session.getSessionType()) || !"ACTIVE".equals(session.getStatus()))
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.13"));
        if (workspaceId != null && !Objects.equals(session.getWorkspaceId(), workspaceId)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.14"));
        }
        if (!Objects.equals(session.getNodeObjectId(), nodeObjectId)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.15"));
        }
        if (projectId != null && !Objects.equals(zero(session.getProjectId()), zero(projectId))) {
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.16"));
        }
        if (episodeId != null && !Objects.equals(zero(session.getEpisodeId()), zero(episodeId))) {
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.17"));
        }
    }

    private static void requirePreviewScope(
            RightHandChatSession session, Long workspaceId, Long projectId, Long episodeId) {
        if (session == null || !"GENERATION".equals(session.getSessionType()) || !"ACTIVE".equals(session.getStatus()))
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.13"));
        if (workspaceId != null && !Objects.equals(session.getWorkspaceId(), workspaceId)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.14"));
        }
        if (projectId != null && !Objects.equals(zero(session.getProjectId()), zero(projectId))) {
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.16"));
        }
        if (episodeId != null && !Objects.equals(zero(session.getEpisodeId()), zero(episodeId))) {
            throw new ServiceException(Messages.get(
                    "error.application_core.generation.service.impl.generation_conversation_store_impl.17"));
        }
    }

    private RightHandChatMessage message(
            Long sessionId,
            long seq,
            String role,
            String status,
            String mediaType,
            Long taskId,
            String clientMessageId,
            String requestHash,
            String content,
            String modelCode,
            String toolCallId,
            Long userId) {
        RightHandChatMessage message = new RightHandChatMessage();
        message.setSessionId(sessionId);
        message.setSeqNo(seq);
        message.setRole(role);
        message.setStatus(status);
        message.setMediaType(mediaType);
        message.setMediaTaskId(taskId);
        message.setClientMessageId(clientMessageId);
        message.setRequestHash(requestHash);
        message.setContentText(limit(content, 1000));
        message.setModelCode(modelCode);
        message.setToolCallId(toolCallId);
        message.setContextAnchor(false);
        message.setDelFlag("0");
        fillCreate(message, userId);
        return message;
    }

    private void insertInputParts(RightHandChatMessage message, StoredMessage input, Long userId) {
        int seq = 0;
        if (StrUtil.isNotBlank(input.content())) {
            insertPart(
                    message, ++seq, new StoredPart("TEXT", input.content(), null, null, null, null, Map.of()), userId);
        }
        if (CollectionUtil.isNotEmpty(input.parts())) {
            for (StoredPart part : input.parts()) insertPart(message, ++seq, part, userId);
        }
    }

    private void insertPart(RightHandChatMessage message, int seq, StoredPart source, Long userId) {
        RightHandChatMessagePart part = new RightHandChatMessagePart();
        part.setMessageId(message.getId());
        part.setPartSeq(seq);
        part.setPartType(source.type());
        part.setSlotName("content");
        part.setTextContent(source.text());
        part.setResourceId(source.resourceId());
        part.setResourceRole(source.resourceRole());
        part.setResourceUrl(source.resourceUrl());
        part.setMimeType(source.mimeType());
        part.setMetadataJson(
                source.metadata() == null || source.metadata().isEmpty() ? null : JSON.toJSONString(source.metadata()));
        part.setContextScope("SESSION");
        part.setDelFlag("0");
        fillCreate(part, userId);
        partMapper.insert(part);
    }

    private void insertResultPart(
            RightHandChatMessage message, String type, String content, String resourceUrl, Long userId) {
        if (StrUtil.isBlank(content) && StrUtil.isBlank(resourceUrl)) return;
        insertPart(
                message,
                1,
                new StoredPart(type, "TEXT".equals(type) ? content : null, null, "RESULT", resourceUrl, null, Map.of()),
                userId);
    }

    private static JSONObject metadata(String json) {
        if (StrUtil.isBlank(json)) return new JSONObject();
        try {
            return JSON.parseObject(json);
        } catch (RuntimeException ignored) {
            return new JSONObject();
        }
    }

    private static String resultContent(MediaTaskResponse task) {
        if (task == null) return null;
        if ("TEXT".equals(task.getMediaType())) return task.getTextContent();
        return resultUrl(task);
    }

    private static String resultUrl(MediaTaskResponse task) {
        if (task == null) return null;
        return StrUtil.isNotBlank(task.getOssUrl()) ? task.getOssUrl() : task.getOriginUrl();
    }

    private static String limit(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private static long zero(Long value) {
        return value == null ? 0L : value;
    }

    private static Long parseUserId(String value) {
        try {
            return value == null ? 0L : Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private static void fillCreate(cn.tolim.righthand.communal.core.domain.BaseEntity entity, Long userId) {
        Date now = new Date();
        entity.setCreateBy(Long.toString(userId == null ? 0L : userId));
        entity.setCreateTime(now);
        entity.setUpdateBy(entity.getCreateBy());
        entity.setUpdateTime(now);
    }
}
