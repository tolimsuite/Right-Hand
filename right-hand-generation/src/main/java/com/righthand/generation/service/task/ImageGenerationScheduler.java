package com.righthand.generation.service.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "right-hand.generation", name = "scheduling-enabled", havingValue = "true", matchIfMissing = true)
public class ImageGenerationScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(ImageGenerationScheduler.class);

    private final ImageGenerationDispatcher dispatcher;
    private final int batchSize;

    public ImageGenerationScheduler(
            ImageGenerationDispatcher dispatcher,
            @Value("${right-hand.generation.dispatch-batch-size:20}") int batchSize) {
        this.dispatcher = dispatcher;
        this.batchSize = batchSize;
    }

    @Scheduled(
            fixedDelayString = "${right-hand.generation.dispatch-delay-ms:1000}",
            initialDelayString = "${right-hand.generation.dispatch-initial-delay-ms:1000}")
    public void dispatchPending() {
        int handled = dispatcher.dispatchPending(batchSize);
        if (handled > 0) {
            LOG.info("Dispatched image generation tasks count={}", handled);
        }
    }
}
