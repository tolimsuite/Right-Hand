package cn.tolim.righthand.domain.canvas;

// Reserved actor identities for background writers that act without an interactive editor.
public final class SystemActor {

    public static final String PREFIX = "system:";
    public static final String TASK_WORKER = PREFIX + "task-worker";

    private SystemActor() {
    }

    public static boolean isSystemActor(String actor) {
        return actor != null && actor.startsWith(PREFIX);
    }
}
