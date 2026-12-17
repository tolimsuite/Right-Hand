package com.righthand.notification.service.campaign;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "right-hand.notification",
        name = "delivery-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class NotificationCampaignScheduler {
    private static final Logger LOG = LoggerFactory.getLogger(NotificationCampaignScheduler.class);

    private final NotificationCampaignService campaignService;

    public NotificationCampaignScheduler(NotificationCampaignService campaignService) {
        this.campaignService = campaignService;
    }

    @Scheduled(fixedDelayString = "${right-hand.notification.campaign-scheduler-delay-ms:15000}")
    public void publishDue() {
        int published = campaignService.publishDue();
        if (published > 0) {
            LOG.info("Published scheduled notification campaigns count={}", published);
        }
    }
}
