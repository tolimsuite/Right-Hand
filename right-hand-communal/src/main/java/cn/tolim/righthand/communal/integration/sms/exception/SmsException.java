package cn.tolim.righthand.communal.integration.sms.exception;

import java.io.Serial;

public class SmsException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public SmsException(String msg) {
        super(msg);
    }
}
