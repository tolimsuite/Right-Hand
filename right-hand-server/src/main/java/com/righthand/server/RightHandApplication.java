package com.righthand.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "com.righthand")
@EntityScan("com.righthand")
@EnableJpaRepositories("com.righthand")
@EnableScheduling
public class RightHandApplication {
    public static void main(String[] args) {
        SpringApplication.run(RightHandApplication.class, args);
    }
}
