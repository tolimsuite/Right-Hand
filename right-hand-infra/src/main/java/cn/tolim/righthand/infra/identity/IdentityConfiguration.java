package cn.tolim.righthand.infra.identity;

import cn.tolim.righthand.domain.identity.IdentityAdministrationService;
import cn.tolim.righthand.domain.identity.LocalIdentityService;
import cn.tolim.righthand.domain.identity.RoleRepository;
import cn.tolim.righthand.domain.identity.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class IdentityConfiguration {

    @Bean
    public JdbcUserRepository userRepository(JdbcClient jdbcClient) {
        return new JdbcUserRepository(jdbcClient);
    }

    @Bean
    public JdbcRoleRepository roleRepository(JdbcClient jdbcClient) {
        return new JdbcRoleRepository(jdbcClient);
    }

    @Bean
    public LocalIdentityService localIdentityService(UserRepository userRepository,
                                                     RoleRepository roleRepository) {
        return new LocalIdentityService(userRepository, roleRepository);
    }

    @Bean
    public IdentityAdministrationService identityAdministrationService(UserRepository userRepository,
                                                                       RoleRepository roleRepository) {
        return new IdentityAdministrationService(userRepository, roleRepository, Clock.systemUTC());
    }
}
