package cn.tolim.righthand.communal.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = SensitiveWordValidator.class)
public @interface SensitiveWordCheck {

    String message() default "内容包含敏感词";

    String fieldName() default "";

    boolean enabled() default true;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
