package cn.tolim.righthand.core.crypto;

import cn.tolim.righthand.communal.integration.crypto.core.CryptoKeyHolder;
import cn.tolim.righthand.communal.integration.crypto.core.EncryptedResponse;
import cn.tolim.righthand.communal.integration.crypto.core.EnvelopeCryptoTemplate;
import cn.tolim.righthand.support.exception.ApiCryptoException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@ControllerAdvice
public class ApiEncryptResponseBodyAdvice implements ResponseBodyAdvice<Object> {

    private static final Logger log = LoggerFactory.getLogger(ApiEncryptResponseBodyAdvice.class);

    private final EnvelopeCryptoTemplate cryptoTemplate;
    private final ObjectMapper objectMapper;

    public ApiEncryptResponseBodyAdvice(EnvelopeCryptoTemplate cryptoTemplate, ObjectMapper objectMapper) {
        this.cryptoTemplate = cryptoTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return org.springframework.http.converter.json.AbstractJackson2HttpMessageConverter.class.isAssignableFrom(
                converterType);
    }

    @Override
    public Object beforeBodyWrite(
            Object body,
            MethodParameter returnType,
            MediaType selectedContentType,
            Class<? extends HttpMessageConverter<?>> selectedConverterType,
            ServerHttpRequest request,
            ServerHttpResponse response) {
        HttpServletRequest servletRequest = servletRequest(request);
        if (servletRequest == null
                || !Boolean.TRUE.equals(servletRequest.getAttribute(ApiCryptoInterceptor.ATTR_ENCRYPT))) {
            return body;
        }
        byte[] aesKey = CryptoKeyHolder.getAesKey();
        if (aesKey == null) {
            return body;
        }
        if (body instanceof EncryptedResponse) {
            return body;
        }
        try {
            byte[] plain = (body == null) ? new byte[0] : objectMapper.writeValueAsBytes(body);
            EnvelopeCryptoTemplate.EncryptedResult result = cryptoTemplate.encryptResponse(plain, aesKey);
            return new EncryptedResponse(result.ivBase64(), result.gzip(), result.bodyBase64());
        } catch (ApiCryptoException e) {
            throw e;
        } catch (Exception e) {
            log.error(
                    Messages.get("log.core.crypto.api_encrypt_response_body_advice.1", servletRequest.getRequestURI()),
                    e);
            throw new ApiCryptoException(Messages.get("error.core.crypto.api_encrypt_response_body_advice.1"), e);
        }
    }

    private HttpServletRequest servletRequest(ServerHttpRequest request) {
        if (request instanceof ServletServerHttpRequest servlet) {
            return servlet.getServletRequest();
        }
        return null;
    }
}
