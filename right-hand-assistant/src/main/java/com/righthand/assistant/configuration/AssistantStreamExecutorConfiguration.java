package com.righthand.assistant.configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AssistantStreamExecutorConfiguration {
    @Bean(destroyMethod = "shutdown")
    public ExecutorService assistantStreamExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
