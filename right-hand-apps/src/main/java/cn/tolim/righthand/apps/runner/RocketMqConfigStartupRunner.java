package cn.tolim.righthand.apps.runner;

import cn.tolim.righthand.communal.integration.rocketmq.config.RocketMqConfigManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Order(1)
public class RocketMqConfigStartupRunner implements ApplicationRunner {
    @Autowired
    private RocketMqConfigManager rocketMqConfigManager;

    @Override
    public void run(ApplicationArguments args) {
        try {
            rocketMqConfigManager.refresh();
            log.info(
                    "[MQ-STARTUP] RocketMQ 开关配置已在启动时从数据库强制加载: mqType={}, enabled={}",
                    rocketMqConfigManager.getMqType(),
                    rocketMqConfigManager.isEnabled());
        } catch (Exception e) {
            log.error("[MQ-STARTUP] 启动时强制加载 RocketMQ 开关配置失败（不阻断启动，退回懒加载兜底）", e);
        }
    }
}
