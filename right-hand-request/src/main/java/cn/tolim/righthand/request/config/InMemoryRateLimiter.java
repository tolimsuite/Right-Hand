package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.ops.SlidingWindowRateLimiter;

public final class InMemoryRateLimiter implements RateLimiter {

    private final SlidingWindowRateLimiter delegate;

    public InMemoryRateLimiter(SlidingWindowRateLimiter delegate) {
        this.delegate = Validate.notNull(delegate, "delegate");
    }

    @Override
    public boolean tryAcquire(String key) {
        return delegate.tryAcquire(key);
    }
}
