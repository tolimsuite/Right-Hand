package cn.tolim.righthand.application.core.tokendance.credential;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.ToString;

@Getter
@ToString(exclude = "apiKey")
public class ResolvedTokenDanceCredential {
    private final Long providerId;
    private final Integer credentialVersion;

    @JsonIgnore
    private final String apiKey;

    public ResolvedTokenDanceCredential(Long providerId, Integer credentialVersion, String apiKey) {
        this.providerId = providerId;
        this.credentialVersion = credentialVersion;
        this.apiKey = apiKey;
    }
}
