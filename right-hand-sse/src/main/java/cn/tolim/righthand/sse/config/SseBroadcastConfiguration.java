package cn.tolim.righthand.sse.config;

import cn.tolim.righthand.sse.stream.RedisSseEventRelay;
import cn.tolim.righthand.sse.stream.SseBroadcastService;
import cn.tolim.righthand.sse.stream.SseEmitterRegistry;
import cn.tolim.righthand.sse.stream.SseEventRelay;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "right-hand.sse.broadcast.redis", havingValue = "true")
public class SseBroadcastConfiguration {

    @Bean
    public SseEventRelay sseEventRelay(SseBroadcastService sseBroadcastService, SseEmitterRegistry sseEmitterRegistry,
                                       StringRedisTemplate redisTemplate, ObjectMapper objectMapper,
                                       @Value("${right-hand.sse.broadcast.channel:right-hand:sse:broadcast}")
                                       String channel) {
        RedisSseEventRelay relay = new RedisSseEventRelay(redisTemplate, objectMapper, sseEmitterRegistry::fanout,
                channel);
        sseBroadcastService.attachRelay(relay);
        return relay;
    }
}
