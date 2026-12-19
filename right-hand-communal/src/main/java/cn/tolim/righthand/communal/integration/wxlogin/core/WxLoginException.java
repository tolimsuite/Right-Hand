package cn.tolim.righthand.communal.integration.wxlogin.core;

public class WxLoginException extends RuntimeException {

    public WxLoginException(String message) {
        super(message);
    }

    public WxLoginException(String message, Throwable cause) {
        super(message, cause);
    }
}
