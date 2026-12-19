package cn.tolim.righthand.application.core.compose.service;

import cn.tolim.righthand.application.core.compose.domain.ComposeBillingSnapshot;

public interface ComposeBillingService {

    ComposeBillingSnapshot quote(long estimatedSeconds, String resolution);

    ComposeBillingSnapshot freeze(Long userId, long estimatedSeconds, String resolution, String traceId);

    void settle(Long userId, long actualSeconds, ComposeBillingSnapshot snapshot, String traceId);

    void refund(Long userId, ComposeBillingSnapshot snapshot, String traceId);
}
