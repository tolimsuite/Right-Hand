package cn.tolim.righthand.core.security.sso;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "right-hand.sso")
public class BrainIdSsoProperties {

    private String issuerUri = "";
    private String clientId = "";
    private String clientSecret = "";
    private String redirectUri = "";
    private String successRedirectUri = "/";
    /** Explicit non-default frontend origins allowed as OIDC returnTo targets (for example the admin SPA). */
    private List<String> allowedRedirectOrigins = new ArrayList<>();

    private String scopes = "openid profile email";
    private int stateTtlMinutes = 5;

    public String getIssuerUri() {
        return issuerUri;
    }

    public void setIssuerUri(String issuerUri) {
        this.issuerUri = issuerUri;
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

    public String getSuccessRedirectUri() {
        return successRedirectUri;
    }

    public void setSuccessRedirectUri(String successRedirectUri) {
        this.successRedirectUri = successRedirectUri;
    }

    public List<String> getAllowedRedirectOrigins() {
        return allowedRedirectOrigins;
    }

    public void setAllowedRedirectOrigins(List<String> allowedRedirectOrigins) {
        this.allowedRedirectOrigins =
                allowedRedirectOrigins == null ? new ArrayList<>() : new ArrayList<>(allowedRedirectOrigins);
    }

    public String getScopes() {
        return scopes;
    }

    public void setScopes(String scopes) {
        this.scopes = scopes;
    }

    public int getStateTtlMinutes() {
        return stateTtlMinutes;
    }

    public void setStateTtlMinutes(int stateTtlMinutes) {
        this.stateTtlMinutes = stateTtlMinutes;
    }
}
