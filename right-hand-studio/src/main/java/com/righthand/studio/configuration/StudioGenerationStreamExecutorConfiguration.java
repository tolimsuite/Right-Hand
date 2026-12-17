package com.righthand.studio.configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class StudioGenerationStreamExecutorConfiguration {
    @Bean(destroyMethod = "shutdown")
    public ExecutorService studioGenerationEventExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
