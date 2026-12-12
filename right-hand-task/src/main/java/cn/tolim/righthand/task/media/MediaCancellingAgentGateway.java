package cn.tolim.righthand.task.media;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.AgentDeltaListener;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.AgentRunResult;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskRepository;

// Cancellation of a provider-hosted media job must reach the provider before the local outcome is final.
public final class MediaCancellingAgentGateway implements AgentGateway {

    private final AgentGateway delegate;
    private final TaskRepository taskRepository;
    private final ProviderPollingService providerPollingService;

    public MediaCancellingAgentGateway(AgentGateway delegate, TaskRepository taskRepository,
                                       ProviderPollingService providerPollingService) {
        this.delegate = Validate.notNull(delegate, "delegate");
        this.taskRepository = Validate.notNull(taskRepository, "taskRepository");
        this.providerPollingService = Validate.notNull(providerPollingService, "providerPollingService");
    }

    @Override
    public AgentRunResult run(Task task, TaskCheckpoint resumeFrom) {
        return delegate.run(task, resumeFrom);
    }

    @Override
    public AgentRunResult runStreaming(Task task, TaskCheckpoint resumeFrom, AgentDeltaListener listener) {
        return delegate.runStreaming(task, resumeFrom, listener);
    }

    @Override
    public void cancel(Id taskId) {
        taskRepository.findById(taskId).ifPresent(providerPollingService::cancelRemote);
        delegate.cancel(taskId);
    }
}
