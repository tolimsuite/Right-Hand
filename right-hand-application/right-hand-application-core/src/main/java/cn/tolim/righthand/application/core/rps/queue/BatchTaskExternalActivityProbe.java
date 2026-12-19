package cn.tolim.righthand.application.core.rps.queue;

public interface BatchTaskExternalActivityProbe {
    boolean supports(String logicalType);

    boolean hasActiveTask(Long projectId, Long episodeId, String logicalType);
}
