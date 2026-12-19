package cn.tolim.righthand.communal.integration.rocketmq.exception;

import java.io.Serial;

public class MqException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public MqException(String msg) {
        super(msg);
    }
}
