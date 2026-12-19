package cn.tolim.righthand.communal.integration.redis.config.properties;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.redisson.config.ReadMode;
import org.redisson.config.SubscriptionMode;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "redisson")
public class RedissonProperties {

    private String keyPrefix;

    private int threads;

    private int nettyThreads;

    private SingleServerConfig singleServerConfig;

    private ClusterServersConfig clusterServersConfig;

    @Data
    @NoArgsConstructor
    public static class SingleServerConfig {

        private String clientName;

        private int connectionMinimumIdleSize;

        private int connectionPoolSize;

        private int idleConnectionTimeout;

        private int timeout;

        private int subscriptionConnectionPoolSize;
    }

    @Data
    @NoArgsConstructor
    public static class ClusterServersConfig {

        private String clientName;

        private int masterConnectionMinimumIdleSize;

        private int masterConnectionPoolSize;

        private int slaveConnectionMinimumIdleSize;

        private int slaveConnectionPoolSize;

        private int idleConnectionTimeout;

        private int timeout;

        private int subscriptionConnectionPoolSize;

        private ReadMode readMode;

        private SubscriptionMode subscriptionMode;
    }
}
