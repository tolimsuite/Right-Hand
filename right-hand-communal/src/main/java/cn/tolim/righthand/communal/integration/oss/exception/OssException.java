package cn.tolim.righthand.communal.integration.oss.exception;

import java.io.Serial;

public class OssException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public OssException(String message) {
        super(message);
    }

    public OssException(String message, Throwable cause) {
        super(message, cause);
    }
}
