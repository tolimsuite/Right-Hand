package cn.tolim.righthand.core.crypto;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.crypto.core.CryptoKeyHolder;
import cn.tolim.righthand.communal.integration.crypto.core.CryptoPolicyResolver;
import cn.tolim.righthand.communal.integration.crypto.core.EnvelopeCryptoTemplate;
import cn.tolim.righthand.support.exception.ApiCryptoException;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.HandlerInterceptor;

public class ApiCryptoInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ApiCryptoInterceptor.class);

    public static final String HEADER_KEY = "X-Encrypt-Key";

    public static final String HEADER_IV = "X-Encrypt-Iv";

    public static final String HEADER_TS = "X-Encrypt-Ts";

    public static final String ATTR_DECRYPT = "RIGHT_HAND_CRYPTO_DECRYPT_REQUEST";

    public static final String ATTR_ENCRYPT = "RIGHT_HAND_CRYPTO_ENCRYPT_RESPONSE";

    private final CryptoPolicyResolver policyResolver;
    private final EnvelopeCryptoTemplate cryptoTemplate;

    public ApiCryptoInterceptor(CryptoPolicyResolver policyResolver, EnvelopeCryptoTemplate cryptoTemplate) {
        this.policyResolver = policyResolver;
        this.cryptoTemplate = cryptoTemplate;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String uri = request.getRequestURI();
        boolean needDecrypt = policyResolver.needDecrypt(uri, handler);
        boolean needEncrypt = policyResolver.needEncrypt(uri, handler);
        if (!needDecrypt && !needEncrypt) {
            return true;
        }
        verifyTimestamp(request, uri);
        String encryptedKey = request.getHeader(HEADER_KEY);
        byte[] aesKey = cryptoTemplate.decryptAesKey(encryptedKey);
        CryptoKeyHolder.setAesKey(aesKey);
        request.setAttribute(ATTR_DECRYPT, needDecrypt);
        request.setAttribute(ATTR_ENCRYPT, needEncrypt);
        return true;
    }

    private void verifyTimestamp(HttpServletRequest request, String uri) {
        long window = cryptoTemplate.getTimestampWindowMs();
        if (window <= 0) {
            return;
        }
        String ts = request.getHeader(HEADER_TS);
        if (StrUtil.isBlank(ts)) {
            log.error(Messages.get("log.core.crypto.api_crypto_interceptor.1", uri));
            throw new ApiCryptoException(Messages.get("error.core.crypto.api_crypto_interceptor.1"));
        }
        long clientTs;
        try {
            clientTs = Long.parseLong(ts.trim());
        } catch (NumberFormatException e) {
            log.error(Messages.get("log.core.crypto.api_crypto_interceptor.2", ts, uri));
            throw new ApiCryptoException(Messages.get("error.core.crypto.api_crypto_interceptor.2"));
        }
        long diff = Math.abs(System.currentTimeMillis() - clientTs);
        if (diff > window) {
            log.error(Messages.get("log.core.crypto.api_crypto_interceptor.3", diff, window, uri));
            throw new ApiCryptoException(Messages.get("error.core.crypto.api_crypto_interceptor.3"));
        }
    }

    @Override
    public void afterCompletion(
            HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        CryptoKeyHolder.clear();
    }
}
