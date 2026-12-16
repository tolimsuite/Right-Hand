package com.righthand.studio.service;

import com.righthand.studio.infrastructure.persistence.StudioGenerationJobEntity;
import com.righthand.studio.infrastructure.persistence.StudioGenerationJobEventEntity;
import com.righthand.studio.infrastructure.persistence.StudioGenerationJobEventRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class StudioGenerationJobEventService {
    private static final int MAX_EVENT_PAGE_SIZE = 200;

    private final StudioGenerationJobEventRepository eventRepository;
    private final StudioGenerationJobEventBroker eventBroker;
    private final ObjectMapper objectMapper;

    public StudioGenerationJobEventService(
            StudioGenerationJobEventRepository eventRepository,
            StudioGenerationJobEventBroker eventBroker,
            ObjectMapper objectMapper) {
        this.eventRepository = eventRepository;
        this.eventBroker = eventBroker;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void append(StudioGenerationJobEntity job, String eventType, Instant now) {
        if (job.getId() == null) {
            throw new IllegalStateException("Studio generation job must be saved before appending events.");
        }
        long nextSeq = eventRepository.findMaxSeq(job.getId()) + 1L;
        eventRepository.save(new StudioGenerationJobEventEntity(
                job.getId(),
                nextSeq,
                eventType,
                job.getStatus(),
                writeSnapshot(job),
                now));
        eventBroker.publishAfterCommit(job.getId());
    }

    @Transactional(readOnly = true)
    public StudioGenerationJobEventPage listAfter(long jobId, long afterSeq, int limit) {
        if (limit < 1 || limit > MAX_EVENT_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "Studio generation job event page size must be between 1 and "
                            + MAX_EVENT_PAGE_SIZE + ": " + limit);
        }
        List<StudioGenerationJobEventEntity> events = eventRepository
                .findByJobIdAndSeqGreaterThanOrderBySeqAsc(
                        jobId, afterSeq, PageRequest.of(0, limit + 1));
        boolean hasMore = events.size() > limit;
        List<StudioGenerationJobEventView> items = events.stream()
                .limit(limit)
                .map(event -> new StudioGenerationJobEventView(
                        event.getSeq(),
                        event.getEventType(),
                        event.getJobStatus(),
                        event.getDataJson(),
                        event.getCreatedAt()))
                .toList();
        return new StudioGenerationJobEventPage(items, hasMore);
    }

    private String writeSnapshot(StudioGenerationJobEntity job) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", job.getId());
        snapshot.put("episodeId", job.getEpisodeId());
        snapshot.put("stage", job.getStage());
        snapshot.put("artifactType", job.getArtifactType());
        snapshot.put("modelCode", job.getModelCode());
        snapshot.put("clientRequestId", job.getClientRequestId());
        snapshot.put("input", job.getInputText());
        snapshot.put("size", job.getSize());
        snapshot.put("workspaceId", job.getWorkspaceId());
        snapshot.put("nodeId", job.getNodeId());
        snapshot.put("status", job.getStatus());
        snapshot.put("billingStatus", job.getBillingStatus());
        snapshot.put("attemptNumber", job.getAttemptNumber());
        snapshot.put("appliedStageRevision", job.getAppliedStageRevision());
        snapshot.put("unitCost", job.getUnitCost());
        snapshot.put("actualCost", job.getActualCost());
        snapshot.put("generationTaskId", job.getGenerationTaskId());
        snapshot.put("resultAssetId", job.getResultAssetId());
        snapshot.put("resultText", job.getResultText());
        snapshot.put("resultJson", job.getResultJson());
        snapshot.put("errorCode", job.getErrorCode());
        snapshot.put("errorMessage", job.getErrorMessage());
        snapshot.put("createdAt", job.getCreatedAt());
        snapshot.put("updatedAt", job.getUpdatedAt());
        snapshot.put("completedAt", job.getCompletedAt());
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Studio generation job event snapshot could not be serialized.", exception);
        }
    }
}
