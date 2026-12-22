package cn.tolim.righthand.application.core.common.error;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ErrorNormalizerTest {

    private static final String TENCENT_HUB_ARREARS =
            "HTTP 402: 403004: The account associated with the API Key is in arrears and the accessed "
                    + "service ID has been isolated. Please top up the account and re-enable the service in the console.";

    @Test
    void classifiesTencentHubArrearsMessageAsQuotaExhausted() {
        TaskErrorResult result = ErrorNormalizer.classifyByMessage(TENCENT_HUB_ARREARS);

        assertEquals(TaskErrorCode.MERCHANT_QUOTA_EXHAUSTED.name(), result.getErrorCode());
    }

    @Test
    void classifiesHttp402WithoutKeywordAsQuotaExhausted() {
        TaskErrorResult result = ErrorNormalizer.classify(null, null, 402, "HTTP 402");

        assertEquals(TaskErrorCode.MERCHANT_QUOTA_EXHAUSTED.name(), result.getErrorCode());
    }

    @Test
    void keepsHttp429AsRateLimited() {
        TaskErrorResult result = ErrorNormalizer.classify(null, null, 429, "HTTP 429");

        assertEquals(TaskErrorCode.UPSTREAM_RATE_LIMITED.name(), result.getErrorCode());
    }
}
