package com.righthand.realtime.configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class RealtimeStreamExecutorConfiguration {
    @Bean(destroyMethod = "shutdown")
    public ExecutorService realtimeStreamExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
