package cn.tolim.righthand.communal.integration.crypto.core;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.crypto.config.ApiCryptoConfig;
import cn.tolim.righthand.support.crypto.EnvelopeCryptoUtils;
import cn.tolim.righthand.support.crypto.GzipUtils;
import cn.tolim.righthand.support.exception.ApiCryptoException;
import cn.tolim.righthand.support.i18n.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class EnvelopeCryptoTemplate {

    private static final Logger log = LoggerFactory.getLogger(EnvelopeCryptoTemplate.class);

    private final ApiCryptoConfigProvider configProvider;

    public EnvelopeCryptoTemplate(ApiCryptoConfigProvider configProvider) {
        this.configProvider = configProvider;
    }

    public byte[] decryptAesKey(String encryptedKeyBase64) {
        ApiCryptoConfig config = configProvider.getConfig();
        if (StrUtil.isBlank(encryptedKeyBase64)) {
            log.error(Messages.get("log.communal.integration.crypto.core.envelope_crypto_template.1"));
            throw new ApiCryptoException(
                    Messages.get("error.communal.integration.crypto.core.envelope_crypto_template.1"));
        }
        if (StrUtil.isBlank(config.getPrivateKey())) {
            log.error(Messages.get("log.communal.integration.crypto.core.envelope_crypto_template.2"));
            throw new ApiCryptoException(
                    Messages.get("error.application_core.auth.service.impl.api_crypto_service_impl.1"));
        }
        byte[] cipher = EnvelopeCryptoUtils.base64Decode(encryptedKeyBase64.trim());
        byte[] aesKey = EnvelopeCryptoUtils.rsaDecrypt(cipher, config.getPrivateKey());
        if (aesKey.length != EnvelopeCryptoUtils.AES_KEY_LENGTH) {
            log.error(Messages.get("log.communal.integration.crypto.core.envelope_crypto_template.3", aesKey.length));
            throw new ApiCryptoException(
                    Messages.get("error.communal.integration.crypto.core.envelope_crypto_template.2"));
        }
        return aesKey;
    }

    public byte[] decryptRequestBody(String bodyBase64, byte[] aesKey, String ivBase64) {
        if (StrUtil.isBlank(ivBase64)) {
            log.error(Messages.get("log.communal.integration.crypto.core.envelope_crypto_template.4"));
            throw new ApiCryptoException(
                    Messages.get("error.communal.integration.crypto.core.envelope_crypto_template.3"));
        }
        byte[] iv = EnvelopeCryptoUtils.base64Decode(ivBase64.trim());
        if (iv.length != EnvelopeCryptoUtils.GCM_IV_LENGTH) {
            log.error(Messages.get("log.communal.integration.crypto.core.envelope_crypto_template.5", iv.length));
            throw new ApiCryptoException(
                    Messages.get("error.communal.integration.crypto.core.envelope_crypto_template.4"));
        }
        byte[] cipher = EnvelopeCryptoUtils.base64Decode(bodyBase64);
        return EnvelopeCryptoUtils.aesGcmDecrypt(cipher, aesKey, iv);
    }

    public EncryptedResult encryptResponse(byte[] plain, byte[] aesKey) {
        ApiCryptoConfig config = configProvider.getConfig();
        if (plain.length > config.getMaxPlainSize()) {
            log.error(Messages.get(
                    "log.communal.integration.crypto.core.envelope_crypto_template.6",
                    plain.length,
                    config.getMaxPlainSize()));
            throw new ApiCryptoException(
                    Messages.get("error.communal.integration.crypto.core.envelope_crypto_template.5"));
        }
        boolean gzip = false;
        byte[] payload = plain;
        if (config.isGzipEnabled() && plain.length >= config.getGzipThreshold()) {
            payload = GzipUtils.compress(plain);
            gzip = true;
        }
        byte[] iv = EnvelopeCryptoUtils.generateIv();
        byte[] cipher = EnvelopeCryptoUtils.aesGcmEncrypt(payload, aesKey, iv);
        return new EncryptedResult(
                EnvelopeCryptoUtils.base64Encode(iv), gzip, EnvelopeCryptoUtils.base64Encode(cipher));
    }

    public long getTimestampWindowMs() {
        return configProvider.getConfig().getTimestampWindowMs();
    }

    public record EncryptedResult(String ivBase64, boolean gzip, String bodyBase64) {}
}
