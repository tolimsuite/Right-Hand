package com.righthand.server;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class BackendApplicationTest {
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void liquibaseCreatesCoreTables() {
        Integer roleCount = jdbcTemplate.queryForObject("select count(*) from rh_identity_role", Integer.class);
        Integer permissionCount = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_permission", Integer.class);
        assertThat(roleCount).isGreaterThanOrEqualTo(2);
        assertThat(permissionCount).isGreaterThanOrEqualTo(17);
        Integer adminPermissionCount = jdbcTemplate.queryForObject(
                "select count(*) from rh_identity_permission where code = 'admin:manage'", Integer.class);
        assertThat(adminPermissionCount).isEqualTo(1);
    }
}
