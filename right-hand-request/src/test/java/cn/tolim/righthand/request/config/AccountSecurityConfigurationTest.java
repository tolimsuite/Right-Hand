package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.web.ApiPaths;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.request.web.AccountStatusFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;

class AccountSecurityConfigurationTest {

    private final AccountSecurityConfiguration configuration = new AccountSecurityConfiguration();

    @Test
    void registersTheAccountStatusFilterForEveryApiRoute() {
        FilterRegistrationBean<AccountStatusFilter> registration = configuration.accountStatusFilter(
                mock(UserRepository.class), new ObjectMapper(), Duration.ofSeconds(30));

        assertInstanceOf(AccountStatusFilter.class, registration.getFilter());
        assertArrayEquals(new String[]{ApiPaths.PREFIX + "/*"}, registration.getUrlPatterns().toArray());
        assertEquals(Integer.MAX_VALUE, registration.getOrder());
    }
}
