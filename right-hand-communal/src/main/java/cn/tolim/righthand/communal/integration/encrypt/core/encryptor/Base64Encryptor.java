package cn.tolim.righthand.communal.integration.encrypt.core.encryptor;

import cn.hutool.core.codec.Base64;
import cn.tolim.righthand.communal.integration.encrypt.core.EncryptContext;
import cn.tolim.righthand.communal.integration.encrypt.enumd.AlgorithmType;
import cn.tolim.righthand.communal.integration.encrypt.enumd.EncodeType;

public class Base64Encryptor extends AbstractEncryptor {

    public Base64Encryptor(EncryptContext context) {
        super(context);
    }

    @Override
    public AlgorithmType algorithm() {
        return AlgorithmType.BASE64;
    }

    @Override
    public String encrypt(String value, EncodeType encodeType) {
        return Base64.encode(value);
    }

    @Override
    public String decrypt(String value) {
        return Base64.decodeStr(value);
    }
}
