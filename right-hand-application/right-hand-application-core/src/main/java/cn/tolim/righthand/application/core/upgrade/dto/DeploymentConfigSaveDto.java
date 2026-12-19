package cn.tolim.righthand.application.core.upgrade.dto;

import lombok.Data;

@Data
public class DeploymentConfigSaveDto {

    private String configPath;

    private String httpPort;
    private String adminPort;
    private String backendPort;
    private String dataRoot;
    private String mysqlRootPassword;
    private String mysqlPort;
    private String dbHost;
    private String dbPort;
    private String dbName;
    private String dbUsername;
    private String dbPassword;
    private String redisHost;
    private String redisPort;
    private String redisUsername;
    private String redisPassword;
    private Boolean clearRedisPassword;
    private String redisDatabase;
    private String tokenSecret;
    private String javaOpts;
    private String dependencyInstallMode;
    private String dependencyRegion;
    private String dockerMirrors;
    private String composeProfiles;
    private String rocketmqEnabled;
    private String rocketmqNameserver;
    private String rocketmqFlushDiskType;
    private String rocketmqAccessKey;
    private String rocketmqSecretKey;
    private Boolean clearRocketmqCredentials;
    private String httpsPort;
    private String httpsEnabled;
    private String httpsPublicDomain;
    private String httpsAdminDomain;
    private String httpsCertPath;
    private String httpsKeyPath;
    private String mysqlBufferPool;
    private String mysqlMaxConnections;
    private String redisMaxmemory;
    private String redisMaxmemoryPolicy;
    private String webNodeOptions;
    private String mqNamesrvJavaOpts;
    private String mqBrokerJavaOpts;
}
