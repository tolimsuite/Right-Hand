package cn.tolim.righthand.core.crypto;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.crypto.core.CryptoKeyHolder;
import cn.tolim.righthand.communal.integration.crypto.core.EnvelopeCryptoTemplate;
import cn.tolim.righthand.support.exception.ApiCryptoException;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

@ControllerAdvice
public class ApiDecryptRequestBodyAdvice extends RequestBodyAdviceAdapter {

    private static final Logger log = LoggerFactory.getLogger(ApiDecryptRequestBodyAdvice.class);

    private final EnvelopeCryptoTemplate cryptoTemplate;

    public ApiDecryptRequestBodyAdvice(EnvelopeCryptoTemplate cryptoTemplate) {
        this.cryptoTemplate = cryptoTemplate;
    }

    @Override
    public boolean supports(
            MethodParameter methodParameter, Type targetType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public HttpInputMessage beforeBodyRead(
            HttpInputMessage inputMessage,
            MethodParameter parameter,
            Type targetType,
            Class<? extends HttpMessageConverter<?>> converterType)
            throws IOException {
        HttpServletRequest request = currentRequest();
        if (request == null || !Boolean.TRUE.equals(request.getAttribute(ApiCryptoInterceptor.ATTR_DECRYPT))) {
            return inputMessage;
        }
        byte[] rawBytes = inputMessage.getBody().readAllBytes();
        String bodyBase64 = new String(rawBytes, StandardCharsets.UTF_8).trim();
        if (StrUtil.isBlank(bodyBase64)) {
            return wrap(inputMessage.getHeaders(), new byte[0]);
        }
        byte[] aesKey = CryptoKeyHolder.getAesKey();
        if (aesKey == null) {
            log.error(Messages.get("log.core.crypto.api_decrypt_request_body_advice.1", request.getRequestURI()));
            throw new ApiCryptoException(
                    Messages.get("error.communal.integration.crypto.core.envelope_crypto_template.1"));
        }
        String iv = request.getHeader(ApiCryptoInterceptor.HEADER_IV);
        byte[] plain = cryptoTemplate.decryptRequestBody(bodyBase64, aesKey, iv);
        return wrap(inputMessage.getHeaders(), plain);
    }

    private HttpInputMessage wrap(HttpHeaders headers, byte[] body) {
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(body);
            }

            @Override
            public HttpHeaders getHeaders() {
                return headers;
            }
        };
    }

    private HttpServletRequest currentRequest() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs == null ? null : attrs.getRequest();
    }
}
