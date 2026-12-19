package cn.tolim.righthand.communal.integration.encrypt.enumd;

import cn.tolim.righthand.communal.integration.encrypt.core.encryptor.*;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum AlgorithmType {
    DEFAULT(null),

    BASE64(Base64Encryptor.class),

    AES(AesEncryptor.class),

    RSA(RsaEncryptor.class),

    SM2(Sm2Encryptor.class),

    SM4(Sm4Encryptor.class);

    private final Class<? extends AbstractEncryptor> clazz;
}
