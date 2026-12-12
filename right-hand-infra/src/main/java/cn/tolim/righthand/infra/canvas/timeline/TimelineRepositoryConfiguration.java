package cn.tolim.righthand.infra.canvas.timeline;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
public class TimelineRepositoryConfiguration {

    @Bean
    public JdbcTimelineTrackRepository timelineTrackRepository(JdbcClient jdbcClient) {
        return new JdbcTimelineTrackRepository(jdbcClient);
    }

    @Bean
    public JdbcTimelineClipRepository timelineClipRepository(JdbcClient jdbcClient) {
        return new JdbcTimelineClipRepository(jdbcClient);
    }
}
