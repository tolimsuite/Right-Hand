package cn.tolim.righthand.communal.annotation;

import cn.tolim.righthand.communal.constant.CacheConstants;
import cn.tolim.righthand.support.enums.LimitType;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimiter {
    public String key() default CacheConstants.RATE_LIMIT_KEY;

    public int time() default 60;

    public int count() default 100;

    public LimitType limitType() default LimitType.DEFAULT;
}
