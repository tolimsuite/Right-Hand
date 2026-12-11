package cn.tolim.righthand.request.channel;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.security.AesGcmCipher;
import cn.tolim.righthand.plugin.llm.SecretResolver;

public final class ChannelSecretResolver implements SecretResolver {

    private static final String SECRET_KEY = "channelSecretKey";

    private final AesGcmCipher cipher;

    public ChannelSecretResolver(AesGcmCipher cipher) {
        this.cipher = cipher;
    }

    @Override
    public String resolve(String ciphertext) {
        if (ciphertext == null || ciphertext.isBlank()) {
            return null;
        }
        if (cipher == null) {
            throw new BizException(CommunalErrorCode.SERVICE_UNAVAILABLE, SECRET_KEY);
        }
        return cipher.decrypt(ciphertext);
    }
}
