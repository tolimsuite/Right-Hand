package cn.tolim.righthand.consumer.canvas.controller;

import cn.tolim.righthand.communal.integration.oss.util.MediaPayloadUrlNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE + 100)
@RestControllerAdvice(assignableTypes = CanvasUserController.class)
@RequiredArgsConstructor
public class CanvasMediaUrlResponseAdvice implements ResponseBodyAdvice<Object> {
    private final MediaPayloadUrlNormalizer normalizer;

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(
            Object body,
            MethodParameter returnType,
            MediaType selectedContentType,
            Class<? extends HttpMessageConverter<?>> selectedConverterType,
            ServerHttpRequest request,
            ServerHttpResponse response) {
        return normalizer.normalize(body);
    }
}
