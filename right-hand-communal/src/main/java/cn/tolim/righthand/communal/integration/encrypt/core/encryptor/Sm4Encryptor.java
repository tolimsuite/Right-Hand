package cn.tolim.righthand.communal.integration.encrypt.core.encryptor;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SmUtil;
import cn.hutool.crypto.symmetric.SM4;
import cn.tolim.righthand.communal.integration.encrypt.core.EncryptContext;
import cn.tolim.righthand.communal.integration.encrypt.enumd.AlgorithmType;
import cn.tolim.righthand.communal.integration.encrypt.enumd.EncodeType;
import cn.tolim.righthand.support.i18n.Messages;
import java.nio.charset.StandardCharsets;

public class Sm4Encryptor extends AbstractEncryptor {

    private final SM4 sm4;

    public Sm4Encryptor(EncryptContext context) {
        super(context);
        String password = context.getPassword();
        if (StrUtil.isBlank(password)) {
            throw new IllegalArgumentException(
                    Messages.get("error.communal.integration.encrypt.core.encryptor.sm4_encryptor.1"));
        }
        if (16 != password.length()) {
            throw new IllegalArgumentException(
                    Messages.get("error.communal.integration.encrypt.core.encryptor.sm4_encryptor.2"));
        }
        this.sm4 = SmUtil.sm4(password.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public AlgorithmType algorithm() {
        return AlgorithmType.SM4;
    }

    @Override
    public String encrypt(String value, EncodeType encodeType) {
        if (encodeType == EncodeType.HEX) {
            return sm4.encryptHex(value);
        } else {
            return sm4.encryptBase64(value);
        }
    }

    @Override
    public String decrypt(String value) {
        return this.sm4.decryptStr(value);
    }
}
