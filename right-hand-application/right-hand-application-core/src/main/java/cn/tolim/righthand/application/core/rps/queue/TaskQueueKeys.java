package cn.tolim.righthand.application.core.rps.queue;

public final class TaskQueueKeys {
    private TaskQueueKeys() {}

    public static final String WAIT_ZSET = "taskq:wait";

    public static final String CTX_PREFIX = "taskq:ctx:";

    public static final String DISPATCH_LOCK_PREFIX = "taskq:dlock:";

    public static final String LEASE_PREFIX = "taskq:lease:";

    public static final String INSTANCE_ALIVE_PREFIX = "taskq:instance:alive:";

    public static final String CANCEL_REQ_PREFIX = "taskq:cancelreq:";

    public static final String OCC_GLOBAL = "taskq:occ:global";
    public static final String OCC_USER_PREFIX = "taskq:occ:user:";

    public static String ctxKey(Long taskId) {
        return CTX_PREFIX + taskId;
    }

    public static String dispatchLockKey(Long taskId) {
        return DISPATCH_LOCK_PREFIX + taskId;
    }

    public static String leaseKey(Long taskId) {
        return LEASE_PREFIX + taskId;
    }

    public static String instanceAliveKey(String instanceId) {
        return INSTANCE_ALIVE_PREFIX + instanceId;
    }

    public static String cancelReqKey(Long taskId) {
        return CANCEL_REQ_PREFIX + taskId;
    }

    public static String userOccKey(Long userId) {
        return OCC_USER_PREFIX + (userId == null ? "anonymous" : userId);
    }
}
