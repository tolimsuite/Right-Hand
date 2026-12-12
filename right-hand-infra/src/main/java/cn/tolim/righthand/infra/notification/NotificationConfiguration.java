package cn.tolim.righthand.infra.notification;

import cn.tolim.righthand.domain.notification.NotificationPublisher;
import cn.tolim.righthand.domain.notification.NotificationRecipients;
import cn.tolim.righthand.domain.notification.NotificationRepository;
import cn.tolim.righthand.domain.notification.NotificationService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class NotificationConfiguration {

    @Bean
    public JdbcNotificationRepository notificationRepository(JdbcClient jdbcClient) {
        return new JdbcNotificationRepository(jdbcClient);
    }

    @Bean
    public JdbcNotificationRecipients notificationRecipients(JdbcClient jdbcClient) {
        return new JdbcNotificationRecipients(jdbcClient);
    }

    @Bean
    public NotificationService notificationService(NotificationRepository notificationRepository,
                                                   NotificationRecipients notificationRecipients) {
        return new NotificationService(notificationRepository, notificationRecipients, Clock.systemUTC());
    }

    @Bean
    public NotificationPublisher notificationPublisher(NotificationService notificationService) {
        return new ResilientNotificationPublisher(notificationService);
    }
}
