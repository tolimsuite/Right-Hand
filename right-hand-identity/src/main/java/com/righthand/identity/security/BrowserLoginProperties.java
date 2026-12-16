package com.righthand.identity.security;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "right-hand.identity.browser")
public class BrowserLoginProperties {
    private boolean enabled;
    private String clientId = "";
    private String clientSecret = "";
    private String redirectUri = "";
    private List<String> scopes = new ArrayList<>(List.of("openid", "profile", "email"));
    private long stateTtlSeconds = 300;
    private long stateCleanupIntervalMs = 60000;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }

    public List<String> getScopes() {
        return scopes;
    }

    public void setScopes(List<String> scopes) {
        this.scopes = scopes;
    }

    public long getStateTtlSeconds() {
        return stateTtlSeconds;
    }

    public void setStateTtlSeconds(long stateTtlSeconds) {
        this.stateTtlSeconds = stateTtlSeconds;
    }

    public long getStateCleanupIntervalMs() {
        return stateCleanupIntervalMs;
    }

    public void setStateCleanupIntervalMs(long stateCleanupIntervalMs) {
        this.stateCleanupIntervalMs = stateCleanupIntervalMs;
    }
}
