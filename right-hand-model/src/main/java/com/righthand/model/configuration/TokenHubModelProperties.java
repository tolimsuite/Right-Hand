package com.righthand.model.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "right-hand.model.tokenhub")
public class TokenHubModelProperties {
    private String region = "ap-guangzhou";
    private String secretIdEnv = "TENCENTCLOUD_SECRET_ID";
    private String secretKeyEnv = "TENCENTCLOUD_SECRET_KEY";
    private String sessionTokenEnv = "TENCENTCLOUD_SESSION_TOKEN";
    private String endpoint;
    private long requestTimeoutMs = 30_000;
    private long connectTimeoutMs = 5_000;

    public String getRegion() {
        return region;
    }

    public void setRegion(String region) {
        this.region = region;
    }

    public String getSecretIdEnv() {
        return secretIdEnv;
    }

    public void setSecretIdEnv(String secretIdEnv) {
        this.secretIdEnv = secretIdEnv;
    }

    public String getSecretKeyEnv() {
        return secretKeyEnv;
    }

    public void setSecretKeyEnv(String secretKeyEnv) {
        this.secretKeyEnv = secretKeyEnv;
    }

    public String getSessionTokenEnv() {
        return sessionTokenEnv;
    }

    public void setSessionTokenEnv(String sessionTokenEnv) {
        this.sessionTokenEnv = sessionTokenEnv;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public long getRequestTimeoutMs() {
        return requestTimeoutMs;
    }

    public void setRequestTimeoutMs(long requestTimeoutMs) {
        this.requestTimeoutMs = requestTimeoutMs;
    }

    public long getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(long connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }
}
