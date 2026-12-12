package cn.tolim.righthand.infra.canvas.storyboard;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
public class StoryboardRepositoryConfiguration {

    @Bean
    public JdbcStoryboardRepository storyboardRepository(JdbcClient jdbcClient, ObjectMapper objectMapper) {
        return new JdbcStoryboardRepository(jdbcClient, new SceneJsonCodec(objectMapper));
    }
}
