package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;

public enum LedgerState {

    RESERVED,
    SETTLED,
    RELEASED;

    static LedgerState fromDatabase(String value) {
        if (value == null) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, "state");
        }
        try {
            return LedgerState.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }
}
