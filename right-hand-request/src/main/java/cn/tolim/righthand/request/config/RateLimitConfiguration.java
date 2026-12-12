package cn.tolim.righthand.request.config;

import cn.tolim.righthand.ops.SlidingWindowRateLimiter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class RateLimitConfiguration {

    private static final String MEMORY_STORE = "memory";
    private static final String REDIS_STORE = "redis";

    @Bean
    public RateLimiter rateLimiter(@Value("${right-hand.rate-limit.store:memory}") String store,
                                   @Value("${right-hand.rate-limit.limit:60}") int limit,
                                   @Value("${right-hand.rate-limit.window:1m}") Duration window,
                                   ObjectProvider<StringRedisTemplate> redisTemplate) {
        return switch (store) {
            case MEMORY_STORE -> new InMemoryRateLimiter(
                    new SlidingWindowRateLimiter(limit, window, Clock.systemUTC()));
            case REDIS_STORE -> new RedisRateLimiter(requireRedis(redisTemplate), limit, window);
            default -> throw new IllegalStateException("Unknown right-hand.rate-limit.store: " + store);
        };
    }

    private static StringRedisTemplate requireRedis(ObjectProvider<StringRedisTemplate> redisTemplate) {
        StringRedisTemplate template = redisTemplate.getIfAvailable();
        if (template == null) {
            throw new IllegalStateException(
                    "right-hand.rate-limit.store=redis requires spring-boot-starter-data-redis");
        }
        return template;
    }
}
