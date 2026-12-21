package cn.tolim.righthand.communal.i18n;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.LocaleResolver;

public class RightHandLocaleResolver implements LocaleResolver {

    public static final String LOCALE_COOKIE_NAME = "RIGHT_HAND_LOCALE";

    private static final String BRAINID_LOCALE_COOKIE_NAME = "BRAINID-locale";

    private static final Locale DEFAULT_LOCALE = Locale.SIMPLIFIED_CHINESE;

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        Locale cookieLocale = resolveCookie(request);
        if (cookieLocale != null) {
            return cookieLocale;
        }
        Locale headerLocale = resolveAcceptLanguage(request);
        return headerLocale != null ? headerLocale : DEFAULT_LOCALE;
    }

    @Override
    public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
        throw new UnsupportedOperationException(
                "RightHandLocaleResolver is read-only; clients persist the locale cookie");
    }

    private Locale resolveCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (!LOCALE_COOKIE_NAME.equals(cookie.getName()) && !BRAINID_LOCALE_COOKIE_NAME.equals(cookie.getName())) {
                continue;
            }
            Locale locale = matchSupported(cookie.getValue());
            if (locale != null) {
                return locale;
            }
        }
        return null;
    }

    private Locale resolveAcceptLanguage(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.ACCEPT_LANGUAGE);
        if (header == null || header.isBlank()) {
            return null;
        }
        try {
            List<Locale.LanguageRange> ranges = Locale.LanguageRange.parse(header);
            for (Locale.LanguageRange range : ranges) {
                Locale locale = matchSupported(range.getRange());
                if (locale != null) {
                    return locale;
                }
            }
        } catch (IllegalArgumentException ignored) {
            return null;
        }
        return null;
    }

    private Locale matchSupported(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("zh")) {
            return Locale.SIMPLIFIED_CHINESE;
        }
        if (normalized.startsWith("en")) {
            return Locale.ENGLISH;
        }
        return null;
    }
}
