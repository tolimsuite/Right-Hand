package cn.tolim.righthand.communal.integration.encrypt.annotation;

import cn.tolim.righthand.communal.integration.encrypt.enumd.AlgorithmType;
import cn.tolim.righthand.communal.integration.encrypt.enumd.EncodeType;
import java.lang.annotation.*;

@Documented
@Inherited
@Target({ElementType.FIELD})
@Retention(RetentionPolicy.RUNTIME)
public @interface EncryptField {

    AlgorithmType algorithm() default AlgorithmType.DEFAULT;

    String password() default "";

    String publicKey() default "";

    String privateKey() default "";

    EncodeType encode() default EncodeType.DEFAULT;
}
