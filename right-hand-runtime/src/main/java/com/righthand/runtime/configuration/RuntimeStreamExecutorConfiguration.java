package com.righthand.runtime.configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class RuntimeStreamExecutorConfiguration {
    @Bean(destroyMethod = "shutdown")
    public ExecutorService runtimeEventExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
