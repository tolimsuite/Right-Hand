package cn.tolim.righthand.infra.identity;

import cn.tolim.righthand.domain.identity.IdentityAdministrationService;
import cn.tolim.righthand.domain.identity.LocalIdentityService;
import cn.tolim.righthand.domain.identity.RoleRepository;
import cn.tolim.righthand.domain.identity.SessionRevocation;
import cn.tolim.righthand.domain.identity.UserRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Clock;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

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
                                                     RoleRepository roleRepository,
                                                     @Value("${right-hand.identity.bootstrap-admin-subjects:}")
                                                     String bootstrapAdminSubjects) {
        return new LocalIdentityService(userRepository, roleRepository,
                bootstrapAdminSubjects(bootstrapAdminSubjects));
    }

    @Bean
    public IdentityAdministrationService identityAdministrationService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            ObjectProvider<SessionRevocation> sessionRevocation) {
        return new IdentityAdministrationService(userRepository, roleRepository, Clock.systemUTC(),
                sessionRevocation.getIfAvailable(SessionRevocation::none));
    }

    static Set<String> bootstrapAdminSubjects(String configured) {
        if (configured == null || configured.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(configured.split(","))
                .map(String::strip)
                .filter(subject -> !subject.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }
}
