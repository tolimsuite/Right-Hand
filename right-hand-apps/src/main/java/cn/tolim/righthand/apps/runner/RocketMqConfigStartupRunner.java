package cn.tolim.righthand.apps.runner;

import cn.tolim.righthand.communal.integration.rocketmq.config.RocketMqConfigManager;
import cn.tolim.righthand.support.i18n.Messages;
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
            log.info(Messages.get(
                    "log.apps.runner.rocket_mq_config_startup_runner.1",
                    rocketMqConfigManager.getMqType(),
                    rocketMqConfigManager.isEnabled()));
        } catch (Exception e) {
            log.error(Messages.get("log.apps.runner.rocket_mq_config_startup_runner.2"), e);
        }
    }
}
