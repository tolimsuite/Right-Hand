package cn.tolim.righthand.application.core.media.reconciliation;

import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;

public interface ProviderSubmitReceiptApplier {
    boolean applyRecordedProviderReceipt(Long taskId, ProviderSubmitResult receipt);

    default boolean recoverReturnedSynchronousExecution(
            cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask task,
            ProviderSubmitResult receipt) {
        return false;
    }
}
