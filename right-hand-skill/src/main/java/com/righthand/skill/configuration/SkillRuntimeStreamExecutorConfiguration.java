package com.righthand.skill.configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class SkillRuntimeStreamExecutorConfiguration {
    @Bean(destroyMethod = "shutdown")
    public ExecutorService skillRuntimeEventExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
