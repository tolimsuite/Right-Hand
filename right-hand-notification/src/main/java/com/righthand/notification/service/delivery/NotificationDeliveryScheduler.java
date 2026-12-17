package com.righthand.notification.service.delivery;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "right-hand.notification",
        name = "delivery-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class NotificationDeliveryScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(NotificationDeliveryScheduler.class);

    private final NotificationDeliveryService deliveryService;

    public NotificationDeliveryScheduler(
            NotificationDeliveryService deliveryService,
            @Value("${right-hand.notification.delivery-delay-ms:5000}") long delayMs) {
        if (delayMs <= 0) {
            throw new IllegalArgumentException(
                    "right-hand.notification.delivery-delay-ms must be positive");
        }
        this.deliveryService = deliveryService;
    }

    @Scheduled(
            fixedDelayString = "${right-hand.notification.delivery-delay-ms:5000}",
            initialDelayString = "${right-hand.notification.delivery-delay-ms:5000}")
    public void deliverDue() {
        int processed = deliveryService.processDue();
        if (processed > 0) {
            LOG.info("Processed notification deliveries count={}", processed);
        }
    }
}
