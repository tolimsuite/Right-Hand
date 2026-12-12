package cn.tolim.righthand.portal.testing;

import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

// Test double that drives the real transaction synchronization lifecycle without a database.
public final class RecordingTransactionManager extends AbstractPlatformTransactionManager {

    private int depth;

    @Override
    protected Object doGetTransaction() {
        return new Object();
    }

    @Override
    protected boolean isExistingTransaction(Object transaction) {
        return depth > 0;
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
        depth++;
    }

    @Override
    protected void doCommit(DefaultTransactionStatus status) {
        depth--;
    }

    @Override
    protected void doRollback(DefaultTransactionStatus status) {
        depth--;
    }
}
