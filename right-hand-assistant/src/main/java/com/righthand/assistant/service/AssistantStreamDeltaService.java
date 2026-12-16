package com.righthand.assistant.service;

import com.righthand.assistant.infrastructure.persistence.AssistantRunEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantRunRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantStreamDeltaEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantStreamDeltaRepository;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AssistantStreamDeltaService {
    private static final String RUNNING_STATUS = "RUNNING";

    private final AssistantStreamDeltaRepository deltaRepository;
    private final AssistantRunRepository runRepository;
    private final AssistantStreamBroker streamBroker;
    private final Clock clock;

    public AssistantStreamDeltaService(
            AssistantStreamDeltaRepository deltaRepository,
            AssistantRunRepository runRepository,
            AssistantStreamBroker streamBroker,
            Clock clock) {
        this.deltaRepository = deltaRepository;
        this.runRepository = runRepository;
        this.streamBroker = streamBroker;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<AssistantStreamDeltaView> appendDelta(long runId, String delta) {
        if (!StringUtils.hasLength(delta)) {
            return Optional.empty();
        }
        AssistantRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Assistant run disappeared: " + runId));
        if (!RUNNING_STATUS.equals(run.getStatus())) {
            return Optional.empty();
        }
        long seq = deltaRepository.findMaxSeq(runId) + 1L;
        AssistantStreamDeltaEntity saved = deltaRepository.saveAndFlush(
                new AssistantStreamDeltaEntity(runId, seq, delta, clock.instant()));
        streamBroker.publishAfterCommit(runId);
        return Optional.of(toView(saved));
    }

    @Transactional(readOnly = true)
    public AssistantStreamDeltaFeed listAfter(long runId, long afterSeq, int limit) {
        List<AssistantStreamDeltaEntity> rows = deltaRepository
                .findByRunIdAndSeqGreaterThanOrderBySeqAsc(runId, afterSeq, PageRequest.of(0, limit + 1));
        boolean hasMore = rows.size() > limit;
        List<AssistantStreamDeltaView> items = rows.stream()
                .limit(limit)
                .map(AssistantStreamDeltaService::toView)
                .toList();
        return new AssistantStreamDeltaFeed(items, hasMore);
    }

    private static AssistantStreamDeltaView toView(AssistantStreamDeltaEntity entity) {
        return new AssistantStreamDeltaView(
                entity.getId(),
                entity.getRunId(),
                entity.getSeq(),
                entity.getDelta(),
                entity.getCreatedAt());
    }
}
