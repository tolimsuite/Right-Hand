package cn.tolim.righthand.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "cn.tolim.righthand")
public class RightHandApplication {

    public static void main(String[] args) {
        SpringApplication.run(RightHandApplication.class, args);
    }

}
