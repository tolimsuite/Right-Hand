package cn.tolim.righthand.application.core.heart;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HeartTaskCancellationService {
    private final HeartGatewayHttpClient httpClient;
    private final HeartTaskStateService stateService;

    public enum Outcome {
        CANCELED,
        TERMINAL,
        IN_PROGRESS
    }

    public record CancelResult(Outcome outcome, ProviderTaskResult providerResult) {}

    public CancelResult cancel(RightHandMediaTask task) {
        if (task == null || StrUtil.isBlank(task.getProviderTaskId())) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_task_cancellation_service.4"));
        }
        HeartGatewayHttpClient.CancelGenerationTaskResult response =
                httpClient.cancelGenerationTask(task.getProviderTaskId());
        if (response.accepted()) {
            ProviderTaskResult canceled = stateService.map(task, response.body());
            if (!MediaTaskStatus.CANCELLED.name().equals(canceled.getStatus())
                    || !Boolean.TRUE.equals(canceled.getTerminalConfirmed())
                    || !Boolean.TRUE.equals(canceled.getQuerySuccessful())) {
                throw new ServiceException(
                        Messages.get("error.application_core.heart.heart_task_cancellation_service.1"));
            }
            return new CancelResult(Outcome.CANCELED, canceled);
        }
        if (response.notCancelable()) {
            ProviderTaskResult current = stateService.query(task);
            if (current == null || !Boolean.TRUE.equals(current.getQuerySuccessful())) {
                throw new ServiceException(Messages.get(
                        "error.application_core.heart.heart_task_cancellation_service.3",
                        StrUtil.blankToDefault(current == null ? null : current.getErrorMessage(), "")));
            }
            if (isTerminal(current)) return new CancelResult(Outcome.TERMINAL, current);
            return new CancelResult(Outcome.IN_PROGRESS, null);
        }
        if (response.cancelUnsupported()) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_task_cancellation_service.2"));
        }
        throw new ServiceException(Messages.get("error.application_core.heart.heart_task_cancellation_service.3", ""));
    }

    private static boolean isTerminal(ProviderTaskResult result) {
        return Boolean.TRUE.equals(result.getQuerySuccessful())
                && Boolean.TRUE.equals(result.getTerminalConfirmed())
                && (MediaTaskStatus.SUCCEEDED.name().equals(result.getStatus())
                        || MediaTaskStatus.FAILED.name().equals(result.getStatus())
                        || MediaTaskStatus.CANCELLED.name().equals(result.getStatus()));
    }
}
