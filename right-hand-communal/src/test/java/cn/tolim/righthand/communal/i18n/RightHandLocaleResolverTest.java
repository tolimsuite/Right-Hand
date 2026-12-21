package cn.tolim.righthand.communal.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RightHandLocaleResolverTest {
    private final RightHandLocaleResolver resolver = new RightHandLocaleResolver();

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void resolvesOwnLocaleCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(RightHandLocaleResolver.LOCALE_COOKIE_NAME, "en-US"));

        assertEquals(Locale.ENGLISH, resolver.resolveLocale(request));
    }

    @Test
    void resolvesBrainIdLocaleCookieWhenOwnCookieIsAbsent() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("BRAINID-locale", "zh-CN"));

        assertEquals(Locale.SIMPLIFIED_CHINESE, resolver.resolveLocale(request));
    }

    @Test
    void fallsBackToAcceptLanguage() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Accept-Language", "en-GB,en;q=0.9");

        assertEquals(Locale.ENGLISH, resolver.resolveLocale(request));
    }

    @Test
    void defaultsToSimplifiedChineseForUnsupportedOrMalformedLocales() {
        MockHttpServletRequest unsupported = new MockHttpServletRequest();
        unsupported.addHeader("Accept-Language", "fr-FR");
        MockHttpServletRequest malformed = new MockHttpServletRequest();
        malformed.addHeader("Accept-Language", "not a locale");

        assertEquals(Locale.SIMPLIFIED_CHINESE, resolver.resolveLocale(unsupported));
        assertEquals(Locale.SIMPLIFIED_CHINESE, resolver.resolveLocale(malformed));
    }

    @Test
    void exposesTheRequestLocaleToTheFilterChainAndRestoresIt() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Accept-Language", "en");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<Locale> observed = new AtomicReference<>();
        FilterChain chain = (filterRequest, filterResponse) -> observed.set(LocaleContextHolder.getLocale());

        new RightHandLocaleContextFilter(resolver).doFilter(request, response, chain);

        assertEquals(Locale.ENGLISH, observed.get());
        assertNull(LocaleContextHolder.getLocaleContext());
    }

    @Test
    void localeIsReadOnly() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThrows(UnsupportedOperationException.class, () -> resolver.setLocale(request, response, Locale.ENGLISH));
    }
}
