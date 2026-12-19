package cn.tolim.righthand.apps;

import org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;

@SpringBootApplication(
        scanBasePackages = "cn.tolim.righthand",
        exclude = {DataSourceAutoConfiguration.class, RocketMQAutoConfiguration.class})
public class RightHandApplication {
    public static void main(String[] args) {
        System.setProperty("spring.devtools.restart.enabled", "false");
        SpringApplication.run(RightHandApplication.class, args);
        System.out.println("启动成功");
    }
}
