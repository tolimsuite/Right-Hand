package com.righthand.identity.configuration;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "right-hand.identity")
public class IdentityProperties {
    private String issuerUri = "";
    private List<String> bootstrapMgtSubjects = new ArrayList<>();

    public String getIssuerUri() {
        return issuerUri;
    }

    public void setIssuerUri(String issuerUri) {
        this.issuerUri = issuerUri;
    }

    public List<String> getBootstrapMgtSubjects() {
        return bootstrapMgtSubjects;
    }

    public void setBootstrapMgtSubjects(List<String> bootstrapMgtSubjects) {
        this.bootstrapMgtSubjects = bootstrapMgtSubjects;
    }

    public boolean isBootstrapMgtSubject(String subject) {
        return bootstrapMgtSubjects.stream().map(String::trim).anyMatch(subject::equals);
    }
}
