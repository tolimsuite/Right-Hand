package cn.tolim.righthand.application.core.tokendance.client;

import lombok.Getter;

@Getter
public class TokenDancePortalException extends RuntimeException {
    private final String errorCode;
    private final boolean outcomeUncertain;

    public TokenDancePortalException(String message, String errorCode, boolean outcomeUncertain) {
        super(message);
        this.errorCode = errorCode;
        this.outcomeUncertain = outcomeUncertain;
    }
}
