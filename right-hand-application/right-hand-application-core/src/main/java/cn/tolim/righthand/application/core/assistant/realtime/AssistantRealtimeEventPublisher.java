package cn.tolim.righthand.application.core.assistant.realtime;

import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@RequiredArgsConstructor
public class AssistantRealtimeEventPublisher {
    private final AssistantRealtimeEventHub eventHub;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publishCommittedRuntimeEvent(RightHandRuntimeEvent event) {
        eventHub.publish(durableSignal(event));
    }

    public void publishAfterCommit(RightHandRuntimeEvent event) {
        AssistantRealtimeSignal signal = durableSignal(event);
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    eventHub.publish(signal);
                }
            });
            return;
        }
        eventHub.publish(signal);
    }

    private AssistantRealtimeSignal durableSignal(RightHandRuntimeEvent event) {
        AssistantRealtimeSignal signal = new AssistantRealtimeSignal();
        signal.setType("RUNTIME_EVENT");
        signal.setEventId(event.getId());
        signal.setSessionId(event.getSessionId());
        signal.setSeq(event.getSeq());
        signal.setRunId(event.getRunId());
        signal.setEventType(event.getEventType());
        signal.setEntityId(event.getEntityId());
        signal.setEntityRevision(event.getEntityRevision());
        signal.setCausationId(event.getCausationId());
        signal.setPayloadJson(event.getPayloadJson());
        signal.setCreateTime(event.getCreateTime());
        return signal;
    }
}
