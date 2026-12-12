package cn.tolim.righthand.request.config;

public interface RateLimiter {

    boolean tryAcquire(String key);
}
