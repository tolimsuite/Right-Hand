package com.righthand.assistant.service.governance;

import com.righthand.sandbox.configuration.SandboxSettings;
import com.righthand.sandbox.domain.SandboxSessionState;
import com.righthand.sandbox.service.SandboxService;
import com.righthand.sandbox.service.SandboxSessionView;
import com.righthand.support.error.DomainException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class AssistantSandboxSessionCleaner {
    private static final Logger LOG = LoggerFactory.getLogger(AssistantSandboxSessionCleaner.class);

    private final SandboxService sandboxService;
    private final SandboxSettings settings;
    private final TransactionTemplate requiresNewTransactions;

    public AssistantSandboxSessionCleaner(
            SandboxService sandboxService,
            SandboxSettings settings,
            PlatformTransactionManager transactionManager) {
        this.sandboxService = sandboxService;
        this.settings = settings;
        this.requiresNewTransactions = new TransactionTemplate(transactionManager);
        this.requiresNewTransactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void terminateSessionsAfterRun(long runId, long ownerUserId) {
        if (!settings.enabled()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    terminateSessions(runId, ownerUserId);
                }
            });
            return;
        }
        terminateSessions(runId, ownerUserId);
    }

    private void terminateSessions(long runId, long ownerUserId) {
        List<SandboxSessionView> sessions;
        try {
            sessions = requiresNewTransactions.execute(status -> sandboxService.findByAssistantRunId(runId));
        } catch (RuntimeException exception) {
            logCleanupFailure(runId, null, exception);
            return;
        }
        for (SandboxSessionView session : sessions) {
            if (session.state() == SandboxSessionState.STOPPED) {
                continue;
            }
            try {
                requiresNewTransactions.executeWithoutResult(status ->
                        sandboxService.terminateSession(session.id(), ownerUserId, false));
            } catch (RuntimeException exception) {
                logCleanupFailure(runId, session.id(), exception);
            }
        }
    }

    private static void logCleanupFailure(long runId, Long sessionId, RuntimeException exception) {
        String detail = exception instanceof DomainException domain
                ? domain.code()
                : exception.getClass().getSimpleName();
        LOG.warn(
                "Assistant sandbox session cleanup failed runId={} sessionId={} error={}",
                runId,
                sessionId,
                detail);
    }
}
