package cn.tolim.righthand.communal.exception.email;

import cn.tolim.righthand.communal.exception.base.BaseException;

public class EmailSendLimitException extends BaseException {
    private static final long serialVersionUID = 1L;

    private Long remainingSeconds;

    public EmailSendLimitException(Long remainingSeconds) {
        super("发送频繁");
        this.remainingSeconds = remainingSeconds;
    }

    public Long getRemainingSeconds() {
        return remainingSeconds;
    }
}
