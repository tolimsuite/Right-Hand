package cn.tolim.righthand.communal.integration.crypto.core;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.crypto.config.ApiCryptoConfig;
import cn.tolim.righthand.support.crypto.EnvelopeCryptoUtils;
import cn.tolim.righthand.support.crypto.GzipUtils;
import cn.tolim.righthand.support.exception.ApiCryptoException;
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
            log.error("接口解密失败: 缺少加密密钥头 X-Encrypt-Key");
            throw new ApiCryptoException("缺少密钥");
        }
        if (StrUtil.isBlank(config.getPrivateKey())) {
            log.error("接口解密失败: 未配置 RSA 私钥 (right_hand_config:api_crypto.private_key)");
            throw new ApiCryptoException("密钥未配置");
        }
        byte[] cipher = EnvelopeCryptoUtils.base64Decode(encryptedKeyBase64.trim());
        byte[] aesKey = EnvelopeCryptoUtils.rsaDecrypt(cipher, config.getPrivateKey());
        if (aesKey.length != EnvelopeCryptoUtils.AES_KEY_LENGTH) {
            log.error("接口解密失败: AES 密钥长度非法, 实际={}字节", aesKey.length);
            throw new ApiCryptoException("密钥非法");
        }
        return aesKey;
    }

    public byte[] decryptRequestBody(String bodyBase64, byte[] aesKey, String ivBase64) {
        if (StrUtil.isBlank(ivBase64)) {
            log.error("接口解密失败: 缺少 IV 头 X-Encrypt-Iv");
            throw new ApiCryptoException("缺少向量");
        }
        byte[] iv = EnvelopeCryptoUtils.base64Decode(ivBase64.trim());
        if (iv.length != EnvelopeCryptoUtils.GCM_IV_LENGTH) {
            log.error("接口解密失败: IV 长度非法, 实际={}字节", iv.length);
            throw new ApiCryptoException("向量非法");
        }
        byte[] cipher = EnvelopeCryptoUtils.base64Decode(bodyBase64);
        return EnvelopeCryptoUtils.aesGcmDecrypt(cipher, aesKey, iv);
    }

    public EncryptedResult encryptResponse(byte[] plain, byte[] aesKey) {
        ApiCryptoConfig config = configProvider.getConfig();
        if (plain.length > config.getMaxPlainSize()) {
            log.error("接口加密失败: 明文超过上限, size={}字节, max={}字节", plain.length, config.getMaxPlainSize());
            throw new ApiCryptoException("数据过大");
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
