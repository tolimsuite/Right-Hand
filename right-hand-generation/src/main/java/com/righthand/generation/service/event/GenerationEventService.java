package com.righthand.generation.service.event;

import com.righthand.generation.entity.GenerationTaskEventEntity;
import com.righthand.generation.repository.GenerationTaskEventRepository;
import com.righthand.realtime.service.hub.RealtimeChannels;
import com.righthand.realtime.service.hub.RealtimeHub;
import com.righthand.realtime.service.hub.RealtimeSignal;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GenerationEventService {
    private final GenerationTaskEventRepository eventRepository;
    private final RealtimeHub realtimeHub;

    public GenerationEventService(GenerationTaskEventRepository eventRepository, RealtimeHub realtimeHub) {
        this.eventRepository = eventRepository;
        this.realtimeHub = realtimeHub;
    }

    @Transactional
    public void append(long taskId, String eventType, Instant now) {
        long nextSeq = eventRepository.findMaxSeq(taskId) + 1L;
        eventRepository.save(new GenerationTaskEventEntity(taskId, nextSeq, eventType, now));
        realtimeHub.publishAfterCommit(new RealtimeSignal(RealtimeChannels.imageGeneration(taskId), nextSeq));
    }
}
