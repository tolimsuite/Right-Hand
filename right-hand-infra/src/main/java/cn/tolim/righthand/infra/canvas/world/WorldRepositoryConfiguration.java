package cn.tolim.righthand.infra.canvas.world;

import cn.tolim.righthand.infra.canvas.storyboard.SceneJsonCodec;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
public class WorldRepositoryConfiguration {

    @Bean
    public JdbcWorldSceneRepository worldSceneRepository(JdbcClient jdbcClient, ObjectMapper objectMapper) {
        return new JdbcWorldSceneRepository(jdbcClient, new SceneJsonCodec(objectMapper));
    }
}
