package cn.tolim.righthand.communal.integration.crypto.core;

import cn.tolim.righthand.communal.integration.crypto.annotation.ApiDecrypt;
import cn.tolim.righthand.communal.integration.crypto.annotation.ApiEncrypt;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.communal.integration.crypto.config.CryptoPathProperties;
import java.lang.reflect.Method;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.method.HandlerMethod;

public class CryptoPolicyResolver {

    private final ApiCryptoConfigProvider configProvider;
    private final CryptoPathProperties pathProperties;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public CryptoPolicyResolver(ApiCryptoConfigProvider configProvider, CryptoPathProperties pathProperties) {
        this.configProvider = configProvider;
        this.pathProperties = pathProperties;
    }

    public boolean isEnabled() {
        return configProvider.getConfig().isEnabled();
    }

    public boolean needDecrypt(String uri, Object handler) {
        if (!isEnabled()) {
            return false;
        }
        HandlerMethod hm = asHandlerMethod(handler);
        if (hm != null && hasAnnotation(hm, CryptoIgnore.class)) {
            return false;
        }
        if (hm != null && hasAnnotation(hm, ApiDecrypt.class)) {
            return true;
        }
        return matchPath(uri);
    }

    public boolean needEncrypt(String uri, Object handler) {
        if (!isEnabled()) {
            return false;
        }
        HandlerMethod hm = asHandlerMethod(handler);
        if (hm != null && hasAnnotation(hm, CryptoIgnore.class)) {
            return false;
        }
        if (hm != null && hasAnnotation(hm, ApiEncrypt.class)) {
            return true;
        }
        return matchPath(uri);
    }

    public boolean matchPath(String uri) {
        for (String pattern : pathProperties.getExcludePatterns()) {
            if (pathMatcher.match(pattern, uri)) {
                return false;
            }
        }
        for (String pattern : pathProperties.getIncludePatterns()) {
            if (pathMatcher.match(pattern, uri)) {
                return true;
            }
        }
        return false;
    }

    private HandlerMethod asHandlerMethod(Object handler) {
        return (handler instanceof HandlerMethod) ? (HandlerMethod) handler : null;
    }

    private <A extends java.lang.annotation.Annotation> boolean hasAnnotation(HandlerMethod hm, Class<A> annotation) {
        Method method = hm.getMethod();
        if (method.isAnnotationPresent(annotation)) {
            return true;
        }
        return hm.getBeanType().isAnnotationPresent(annotation);
    }
}
