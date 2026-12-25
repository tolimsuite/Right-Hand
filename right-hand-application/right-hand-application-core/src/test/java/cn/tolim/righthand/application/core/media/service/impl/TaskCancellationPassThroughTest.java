package cn.tolim.righthand.application.core.media.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.billing.service.BillingFacadeService;
import cn.tolim.righthand.application.core.compose.service.ComposeCompletionService;
import cn.tolim.righthand.application.core.heart.HeartTaskCancellationService;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.service.MediaConcurrencyLimiter;
import cn.tolim.righthand.application.core.media.service.MediaTaskArchiveService;
import cn.tolim.righthand.application.core.modelhealth.service.ModelHealthRecorder;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

class TaskCancellationPassThroughTest {
    private static final Long TASK_ID = 1L;
    private static final Long USER_ID = 7L;

    private RightHandMediaTaskMapper mapper;
    private HeartTaskCancellationService heartCancellation;
    private TaskCompletionServiceImpl service;

    @BeforeEach
    void setUp() {
        mapper = mock(RightHandMediaTaskMapper.class);
        heartCancellation = mock(HeartTaskCancellationService.class);
        service = new TaskCompletionServiceImpl(
                mapper,
                mock(BillingFacadeService.class),
                mock(MediaConcurrencyLimiter.class),
                mock(ApplicationEventPublisher.class),
                mock(ComposeCompletionService.class),
                mock(MediaTaskArchiveService.class),
                mock(ModelHealthRecorder.class),
                mock(KlingTerminalFailureRecorder.class));
        ReflectionTestUtils.setField(service, "heartTaskCancellationService", heartCancellation);
    }

    @Test
    void acceptedHeartCancelWritesCancelledThroughExistingCompleteTask() {
        RightHandMediaTask running = task("RUNNING");
        RightHandMediaTask cancelled = task("CANCELLED");
        ProviderTaskResult cancelResult = ProviderTaskResult.builder()
                .status(MediaTaskStatus.CANCELLED.name())
                .providerStatus("canceled")
                .querySuccessful(true)
                .terminalConfirmed(true)
                .build();
        when(mapper.selectById(TASK_ID)).thenReturn(running, cancelled);
        when(heartCancellation.cancel(running))
                .thenReturn(new HeartTaskCancellationService.CancelResult(
                        HeartTaskCancellationService.Outcome.CANCELED, cancelResult));
        TaskCompletionServiceImpl spyService = spy(service);
        doReturn(true).when(spyService).completeTask(eq(TASK_ID), same(cancelResult));

        String state = spyService.cancelQueuedUserTask(TASK_ID, USER_ID);

        assertEquals("CANCELLED", state);
        verify(spyService).completeTask(eq(TASK_ID), same(cancelResult));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void heartCancelConflictUsesActualTerminalStateAndDoesNotWriteCancelled() {
        RightHandMediaTask running = task("RUNNING");
        RightHandMediaTask succeeded = task("SUCCEEDED");
        ProviderTaskResult succeededResult = ProviderTaskResult.builder()
                .status(MediaTaskStatus.SUCCEEDED.name())
                .providerStatus("success")
                .querySuccessful(true)
                .terminalConfirmed(true)
                .resultUrl("https://cdn.example.test/v.mp4")
                .build();
        when(mapper.selectById(TASK_ID)).thenReturn(running, succeeded);
        when(heartCancellation.cancel(running))
                .thenReturn(new HeartTaskCancellationService.CancelResult(
                        HeartTaskCancellationService.Outcome.TERMINAL, succeededResult));
        TaskCompletionServiceImpl spyService = spy(service);
        doReturn(true).when(spyService).completeTask(eq(TASK_ID), same(succeededResult));

        String state = spyService.cancelQueuedUserTask(TASK_ID, USER_ID);

        assertEquals("FINISHED", state);
        verify(spyService).completeTask(eq(TASK_ID), same(succeededResult));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void heartCancelConflictWithRunningTaskLeavesStateInProgress() {
        RightHandMediaTask running = task("RUNNING");
        when(mapper.selectById(TASK_ID)).thenReturn(running);
        when(heartCancellation.cancel(running))
                .thenReturn(new HeartTaskCancellationService.CancelResult(
                        HeartTaskCancellationService.Outcome.IN_PROGRESS, null));
        TaskCompletionServiceImpl spyService = spy(service);

        String state = spyService.cancelQueuedUserTask(TASK_ID, USER_ID);

        assertEquals("IN_PROGRESS", state);
        verify(spyService, never()).completeTask(anyLong(), any());
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void heartCancelFailurePropagatesWithoutChangingState() {
        RightHandMediaTask running = task("RUNNING");
        when(mapper.selectById(TASK_ID)).thenReturn(running);
        when(heartCancellation.cancel(running)).thenThrow(new ServiceException("Heart 取消失败"));
        TaskCompletionServiceImpl spyService = spy(service);

        assertThrows(ServiceException.class, () -> spyService.cancelQueuedUserTask(TASK_ID, USER_ID));

        verify(spyService, never()).completeTask(anyLong(), any());
        verify(mapper, never()).update(any(), any());
    }

    @Test
    void repeatedCancelIsIdempotentAndDoesNotCallHeart() {
        when(mapper.selectById(TASK_ID)).thenReturn(task("CANCELLED"));

        String state = service.cancelQueuedUserTask(TASK_ID, USER_ID);

        assertEquals("ALREADY_CANCELLED", state);
        verifyNoInteractions(heartCancellation);
    }

    @Test
    void foreignTaskIsRejectedBeforeCallingHeart() {
        when(mapper.selectById(TASK_ID)).thenReturn(task("RUNNING"));

        assertThrows(ServiceException.class, () -> service.cancelQueuedUserTask(TASK_ID, 8L));

        verifyNoInteractions(heartCancellation);
    }

    @Test
    void lateSuccessDoesNotOverwriteCancelledTask() {
        when(mapper.selectById(TASK_ID)).thenReturn(task("CANCELLED"));
        ProviderTaskResult lateSuccess = ProviderTaskResult.builder()
                .status(MediaTaskStatus.SUCCEEDED.name())
                .providerStatus("success")
                .querySuccessful(true)
                .terminalConfirmed(true)
                .resultUrl("https://cdn.example.test/v.mp4")
                .build();

        assertFalse(service.completeTask(TASK_ID, lateSuccess));

        verify(mapper, never()).update(any(), any());
    }

    private static RightHandMediaTask task(String status) {
        RightHandMediaTask task = new RightHandMediaTask();
        task.setId(TASK_ID);
        task.setUserId(USER_ID);
        task.setBizTaskType("canvas_node");
        task.setMediaType("VIDEO");
        task.setStatus(status);
        task.setDispatchMode("HEART_ASYNC");
        task.setProviderTaskId("task_h1");
        return task;
    }
}
