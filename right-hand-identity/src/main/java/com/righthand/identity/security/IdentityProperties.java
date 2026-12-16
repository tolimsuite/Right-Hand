package com.righthand.identity.security;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "right-hand.identity")
public class IdentityProperties {
    private String issuerUri = "";
    private String jwkSetUri = "";
    private String audience = "";
    private List<String> bootstrapAdminSubjects = new ArrayList<>();

    public String getIssuerUri() {
        return issuerUri;
    }

    public void setIssuerUri(String issuerUri) {
        this.issuerUri = issuerUri;
    }

    public String getJwkSetUri() {
        return jwkSetUri;
    }

    public void setJwkSetUri(String jwkSetUri) {
        this.jwkSetUri = jwkSetUri;
    }

    public String getAudience() {
        return audience;
    }

    public void setAudience(String audience) {
        this.audience = audience;
    }

    public List<String> getBootstrapAdminSubjects() {
        return bootstrapAdminSubjects;
    }

    public void setBootstrapAdminSubjects(List<String> bootstrapAdminSubjects) {
        this.bootstrapAdminSubjects = bootstrapAdminSubjects;
    }

    public boolean isBootstrapAdminSubject(String subject) {
        return bootstrapAdminSubjects.stream().map(String::trim).anyMatch(subject::equals);
    }
}
