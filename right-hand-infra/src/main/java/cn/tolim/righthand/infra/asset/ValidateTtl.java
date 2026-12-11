package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Duration;

final class ValidateTtl {

    private ValidateTtl() {
    }

    static void requirePositive(Duration ttl) {
        Validate.isTrue(ttl != null && !ttl.isZero() && !ttl.isNegative(),
                CommunalErrorCode.INVALID_ARGUMENT, "ttl");
    }
}
