package com.righthand.notification.service.notification;

import com.righthand.communal.event.ImageGenerationCompletedEvent;
import com.righthand.communal.event.ImageGenerationFailedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class GenerationNotificationListener {
    private static final Logger LOG = LoggerFactory.getLogger(GenerationNotificationListener.class);
    private static final String RESOURCE_TYPE = "IMAGE_GENERATION_TASK";
    private static final String COMPLETED_TYPE = "IMAGE_GENERATION_SUCCEEDED";
    private static final String FAILED_TYPE = "IMAGE_GENERATION_FAILED";

    private final NotificationService notificationService;

    public GenerationNotificationListener(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onImageGenerationCompleted(ImageGenerationCompletedEvent event) {
        createSafely(new CreateNotificationCommand(
                event.ownerUserId(),
                COMPLETED_TYPE,
                "Image generation completed",
                "Image generation task " + event.taskId() + " completed successfully.",
                RESOURCE_TYPE,
                Long.toString(event.taskId()),
                "image-generation:" + event.taskId() + ":succeeded"),
                event.taskId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onImageGenerationFailed(ImageGenerationFailedEvent event) {
        createSafely(new CreateNotificationCommand(
                event.ownerUserId(),
                FAILED_TYPE,
                "Image generation failed",
                "Image generation task " + event.taskId() + " failed with error code "
                        + event.errorCode() + ".",
                RESOURCE_TYPE,
                Long.toString(event.taskId()),
                "image-generation:" + event.taskId() + ":failed"),
                event.taskId());
    }

    private void createSafely(CreateNotificationCommand command, long taskId) {
        try {
            notificationService.create(command);
        } catch (RuntimeException exception) {
            LOG.error("Notification creation failed taskId={} type={}", taskId, command.type(), exception);
        }
    }
}
