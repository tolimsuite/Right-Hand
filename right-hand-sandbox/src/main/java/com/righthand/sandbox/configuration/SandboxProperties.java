package com.righthand.sandbox.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "right-hand.sandbox")
public class SandboxProperties {
    private boolean enabled;
    private boolean cleanupEnabled = true;
    private long cleanupDelayMs = 60000;
    private int cleanupBatchSize = 100;
    private int maxCodeLength = 100_000;
    private int maxCommandLength = 16_384;
    private int maxOutputChars = 200_000;
    private int maxFileBytes = 1_048_576;
    private Tencent tencent = new Tencent();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isCleanupEnabled() {
        return cleanupEnabled;
    }

    public void setCleanupEnabled(boolean cleanupEnabled) {
        this.cleanupEnabled = cleanupEnabled;
    }

    public long getCleanupDelayMs() {
        return cleanupDelayMs;
    }

    public void setCleanupDelayMs(long cleanupDelayMs) {
        this.cleanupDelayMs = cleanupDelayMs;
    }

    public int getCleanupBatchSize() {
        return cleanupBatchSize;
    }

    public void setCleanupBatchSize(int cleanupBatchSize) {
        this.cleanupBatchSize = cleanupBatchSize;
    }

    public int getMaxCodeLength() {
        return maxCodeLength;
    }

    public void setMaxCodeLength(int maxCodeLength) {
        this.maxCodeLength = maxCodeLength;
    }

    public int getMaxCommandLength() {
        return maxCommandLength;
    }

    public void setMaxCommandLength(int maxCommandLength) {
        this.maxCommandLength = maxCommandLength;
    }

    public int getMaxOutputChars() {
        return maxOutputChars;
    }

    public void setMaxOutputChars(int maxOutputChars) {
        this.maxOutputChars = maxOutputChars;
    }

    public int getMaxFileBytes() {
        return maxFileBytes;
    }

    public void setMaxFileBytes(int maxFileBytes) {
        this.maxFileBytes = maxFileBytes;
    }

    public Tencent getTencent() {
        return tencent;
    }

    public void setTencent(Tencent tencent) {
        this.tencent = tencent;
    }

    public static class Tencent {
        private String domain = "ap-guangzhou.tencentags.com";
        private String apiKeyEnv = "TENCENT_AGS_API_KEY";
        private String authMode = "SDK";
        private String region = "ap-guangzhou";
        private String secretIdEnv = "TENCENTCLOUD_SECRET_ID";
        private String secretKeyEnv = "TENCENTCLOUD_SECRET_KEY";
        private String sessionTokenEnv = "TENCENTCLOUD_SESSION_TOKEN";
        private String sdkEndpoint;
        private String defaultTemplate = "code-interpreter-v1";
        private int defaultTimeoutSeconds = 300;
        private int maxTimeoutSeconds = 86400;
        private long requestTimeoutMs = 60000;
        private long executionTimeoutMs = 600000;
        private int commandTimeoutSeconds = 300;
        private String apiBaseUrl;
        private String envdUrlTemplate;

        public String getDomain() {
            return domain;
        }

        public void setDomain(String domain) {
            this.domain = domain;
        }

        public String getApiKeyEnv() {
            return apiKeyEnv;
        }

        public void setApiKeyEnv(String apiKeyEnv) {
            this.apiKeyEnv = apiKeyEnv;
        }

        public String getAuthMode() {
            return authMode;
        }

        public void setAuthMode(String authMode) {
            this.authMode = authMode;
        }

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

        public String getSdkEndpoint() {
            return sdkEndpoint;
        }

        public void setSdkEndpoint(String sdkEndpoint) {
            this.sdkEndpoint = sdkEndpoint;
        }

        public String getDefaultTemplate() {
            return defaultTemplate;
        }

        public void setDefaultTemplate(String defaultTemplate) {
            this.defaultTemplate = defaultTemplate;
        }

        public int getDefaultTimeoutSeconds() {
            return defaultTimeoutSeconds;
        }

        public void setDefaultTimeoutSeconds(int defaultTimeoutSeconds) {
            this.defaultTimeoutSeconds = defaultTimeoutSeconds;
        }

        public int getMaxTimeoutSeconds() {
            return maxTimeoutSeconds;
        }

        public void setMaxTimeoutSeconds(int maxTimeoutSeconds) {
            this.maxTimeoutSeconds = maxTimeoutSeconds;
        }

        public long getRequestTimeoutMs() {
            return requestTimeoutMs;
        }

        public void setRequestTimeoutMs(long requestTimeoutMs) {
            this.requestTimeoutMs = requestTimeoutMs;
        }

        public long getExecutionTimeoutMs() {
            return executionTimeoutMs;
        }

        public void setExecutionTimeoutMs(long executionTimeoutMs) {
            this.executionTimeoutMs = executionTimeoutMs;
        }

        public int getCommandTimeoutSeconds() {
            return commandTimeoutSeconds;
        }

        public void setCommandTimeoutSeconds(int commandTimeoutSeconds) {
            this.commandTimeoutSeconds = commandTimeoutSeconds;
        }

        public String getApiBaseUrl() {
            return apiBaseUrl;
        }

        public void setApiBaseUrl(String apiBaseUrl) {
            this.apiBaseUrl = apiBaseUrl;
        }

        public String getEnvdUrlTemplate() {
            return envdUrlTemplate;
        }

        public void setEnvdUrlTemplate(String envdUrlTemplate) {
            this.envdUrlTemplate = envdUrlTemplate;
        }
    }
}
