package cn.tolim.righthand.application.core.director;

import cn.tolim.righthand.support.i18n.Messages;
import lombok.Getter;

@Getter
public final class DirectorException extends RuntimeException {
    private final String errorCode;
    private final int status;

    public DirectorException(String code, int status, String message) {
        super(message);
        this.errorCode = code;
        this.status = status;
    }

    public static DirectorException invalid() {
        return new DirectorException(
                "INVALID_ARGUMENT", 400, Messages.get("error.application_core.director.director_exception.1"));
    }

    public static DirectorException conflict(String code) {
        return new DirectorException(code, 409, Messages.get("error.application_core.director.director_exception.2"));
    }

    public static DirectorException denied() {
        return new DirectorException(
                "FORBIDDEN", 403, Messages.get("error.application_core.director.director_exception.3"));
    }
}
