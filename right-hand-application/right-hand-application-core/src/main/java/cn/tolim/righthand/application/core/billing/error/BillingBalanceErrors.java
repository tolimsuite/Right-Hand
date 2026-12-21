package cn.tolim.righthand.application.core.billing.error;

import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Objects;

public final class BillingBalanceErrors {
    private BillingBalanceErrors() {}

    public static ServiceException preholdNotEnough() {
        return new ServiceException(Messages.get("error.application_core.billing.error.billing_balance_errors.1"))
                .setDetailMessage(TaskErrorCode.USER_PREHOLD_BALANCE_NOT_ENOUGH.name());
    }

    public static ServiceException balanceNotEnough() {
        return new ServiceException(Messages.get("error.application_core.billing.error.billing_balance_errors.2"))
                .setDetailMessage(TaskErrorCode.USER_BALANCE_NOT_ENOUGH.name());
    }

    public static boolean isPreholdNotEnough(Throwable throwable) {
        Throwable current = throwable;
        int depth = 0;
        while (Objects.nonNull(current) && depth < 10) {
            if (current instanceof ServiceException serviceException
                    && TaskErrorCode.USER_PREHOLD_BALANCE_NOT_ENOUGH
                            .name()
                            .equals(serviceException.getDetailMessage())) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }
}
