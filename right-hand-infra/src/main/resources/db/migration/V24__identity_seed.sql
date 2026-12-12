insert into roles (role_id, code, name, created_at) values
    ('00000000-0000-0000-0000-0000000000a1', 'ADMIN', 'Administrator', '2026-12-01 00:00:00+00'),
    ('00000000-0000-0000-0000-0000000000a2', 'USER', 'User', '2026-12-01 00:00:00+00');

insert into permissions (permission_code, name) values
    ('mgt.access', 'Management API access'),
    ('identity.read', 'Read users, roles, and permissions'),
    ('identity.admin', 'Change user status and role assignments'),
    ('audit.read', 'Read audit events'),
    ('billing.admin', 'Manage billing limits and credits'),
    ('channel.admin', 'Manage channels'),
    ('plugin.admin', 'Manage plugins'),
    ('protocol.admin', 'Manage protocols');

insert into role_permissions (role_id, permission_code)
select '00000000-0000-0000-0000-0000000000a1', permission_code from permissions;
