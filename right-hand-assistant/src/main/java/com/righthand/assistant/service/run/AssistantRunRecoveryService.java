package com.righthand.assistant.service.run;

import com.righthand.assistant.entity.run.AssistantRunEntity;
import com.righthand.assistant.repository.run.AssistantRunRepository;
import com.righthand.assistant.service.governance.AssistantSandboxSessionCleaner;
import com.righthand.assistant.service.stream.AssistantStreamBroker;
import com.righthand.billing.service.account.BillingService;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AssistantRunRecoveryService {
    public static final String TIMEOUT_ERROR_CODE = "ASSISTANT_RUN_TIMEOUT";
    private static final String TIMEOUT_ERROR_MESSAGE = "Assistant run timed out before completion.";
    private static final String RUNNING_STATUS = "RUNNING";
    private static final String BILLING_BIZ_TYPE = "ASSISTANT_RUN";
    private static final Logger LOG = LoggerFactory.getLogger(AssistantRunRecoveryService.class);

    private final AssistantRunRepository runRepository;
    private final BillingService billingService;
    private final AssistantStreamBroker streamBroker;
    private final AssistantSandboxSessionCleaner sandboxSessionCleaner;
    private final Clock clock;
    private final TransactionTemplate transactions;
    private final long timeoutSeconds;
    private final int batchSize;

    public AssistantRunRecoveryService(
            AssistantRunRepository runRepository,
            BillingService billingService,
            AssistantStreamBroker streamBroker,
            AssistantSandboxSessionCleaner sandboxSessionCleaner,
            Clock clock,
            PlatformTransactionManager transactionManager,
            @Value("${right-hand.assistant.recovery-timeout-seconds:300}") long timeoutSeconds,
            @Value("${right-hand.assistant.recovery-batch-size:50}") int batchSize) {
        if (timeoutSeconds < 1) {
            throw new IllegalArgumentException("recovery-timeout-seconds must be at least 1");
        }
        if (batchSize < 1) {
            throw new IllegalArgumentException("recovery-batch-size must be at least 1");
        }
        this.runRepository = runRepository;
        this.billingService = billingService;
        this.streamBroker = streamBroker;
        this.sandboxSessionCleaner = sandboxSessionCleaner;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.timeoutSeconds = timeoutSeconds;
        this.batchSize = batchSize;
    }

    public int recoverStuckRuns() {
        Instant cutoff = clock.instant().minusSeconds(timeoutSeconds);
        List<Long> runIds = runRepository.findStuckRunIds(cutoff, PageRequest.of(0, batchSize));
        int recovered = 0;
        for (Long runId : runIds) {
            try {
                if (recoverRun(runId)) {
                    recovered += 1;
                }
            } catch (RuntimeException exception) {
                LOG.error("Assistant run recovery failed runId={}", runId, exception);
            }
        }
        return recovered;
    }

    public boolean recoverRun(long runId) {
        return Boolean.TRUE.equals(transactions.execute(status -> recoverLocked(runId)));
    }

    private boolean recoverLocked(long runId) {
        AssistantRunEntity run = runRepository.findByIdForUpdate(runId)
                .orElseThrow(() -> new IllegalStateException("Assistant run disappeared: " + runId));
        Instant now = clock.instant();
        if (!RUNNING_STATUS.equals(run.getStatus())
                || !run.getUpdatedAt().isBefore(now.minusSeconds(timeoutSeconds))) {
            return false;
        }
        if (run.getUnitCost().signum() > 0) {
            billingService.refund(
                    run.getOwnerUserId(),
                    runId,
                    run.getBillingTraceId(),
                    run.getUnitCost(),
                    BILLING_BIZ_TYPE);
        }
        run.markFailed(TIMEOUT_ERROR_CODE, TIMEOUT_ERROR_MESSAGE, now);
        runRepository.save(run);
        sandboxSessionCleaner.terminateSessionsAfterRun(run.getId(), run.getOwnerUserId());
        streamBroker.publishAfterCommit(runId);
        return true;
    }
}
