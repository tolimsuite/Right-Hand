package cn.tolim.righthand.application.quartz.task;

import cn.tolim.righthand.application.core.seo.service.SeoManagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component("seoSubmissionTask")
@RequiredArgsConstructor
public class SeoSubmissionTask {
    private final SeoManagementService seoManagementService;

    public void tick() {
        seoManagementService.scheduledTick();
    }
}
