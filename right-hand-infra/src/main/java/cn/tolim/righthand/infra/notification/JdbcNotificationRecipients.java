package cn.tolim.righthand.infra.notification;

import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.notification.NotificationRecipients;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.List;

public final class JdbcNotificationRecipients implements NotificationRecipients {

    private final JdbcClient jdbc;

    public JdbcNotificationRecipients(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public List<String> subjectsWithPermission(String permissionCode) {
        Validate.notBlank(permissionCode, "permissionCode");
        return jdbc.sql("""
                        select distinct u.brainid_sub from users u
                        join user_roles ur on ur.user_id = u.user_id
                        join role_permissions rp on rp.role_id = ur.role_id
                        where rp.permission_code = :permissionCode and u.status = 'ACTIVE'
                        order by u.brainid_sub
                        """)
                .param("permissionCode", permissionCode)
                .query(String.class)
                .list();
    }
}
