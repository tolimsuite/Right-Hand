package cn.tolim.righthand.application.core.assistant.source.config;

import cn.tolim.righthand.application.core.assistant.source.service.AssistantSourceImportService;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        name = "right-hand.assistant.source.recovery-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class AssistantSourceRecoveryConfiguration {
    @Bean(destroyMethod = "shutdown")
    ThreadPoolTaskScheduler assistantSourceRecoveryScheduler(
            AssistantSourceImportService imports,
            @Value("${right-hand.assistant.source.recovery-delay-ms:15000}") long delayMillis) {
        if (delayMillis < 1000 || delayMillis > 3600000) {
            throw new IllegalArgumentException(
                    "right-hand.assistant.source.recovery-delay-ms must be between 1000 and 3600000");
        }
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("assistant-source-recovery-");
        scheduler.setWaitForTasksToCompleteOnShutdown(false);
        scheduler.setAwaitTerminationSeconds(10);
        scheduler.initialize();
        scheduler.scheduleWithFixedDelay(imports::recoverExpiredImports, Duration.ofMillis(delayMillis));
        return scheduler;
    }
}
