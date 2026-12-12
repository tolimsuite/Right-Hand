package cn.tolim.righthand.canvas.operation;

import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.util.ArrayList;
import java.util.List;

// Test double that drives the real transaction synchronization lifecycle without a database.
final class RecordingTransactionManager extends AbstractPlatformTransactionManager {

    private final List<String> events = new ArrayList<>();
    private int depth;
    private int begun;
    private int committed;
    private int rolledBack;

    List<String> events() {
        return List.copyOf(events);
    }

    int begun() {
        return begun;
    }

    int committed() {
        return committed;
    }

    int rolledBack() {
        return rolledBack;
    }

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
        begun++;
        events.add("begin");
    }

    @Override
    protected void doCommit(DefaultTransactionStatus status) {
        depth--;
        committed++;
        events.add("commit");
    }

    @Override
    protected void doRollback(DefaultTransactionStatus status) {
        depth--;
        rolledBack++;
        events.add("rollback");
    }
}
