package cn.tolim.righthand.application.core.tokendance.client;

import java.math.BigDecimal;
import lombok.Data;

public final class TokenDancePortalModels {
    private TokenDancePortalModels() {}

    @Data
    public static class Balance {
        private BigDecimal creditsMicros;
        private BigDecimal creditsUsedMicros;
        private BigDecimal balanceMicros;
    }
}
