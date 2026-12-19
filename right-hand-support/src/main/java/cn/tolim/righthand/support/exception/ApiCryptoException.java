package cn.tolim.righthand.support.exception;

public class ApiCryptoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ApiCryptoException(String message) {
        super(message);
    }

    public ApiCryptoException(String message, Throwable cause) {
        super(message, cause);
    }
}
