insert into permissions (permission_code, name) values
    ('approval.admin', 'Decide and manage approvals')
on conflict (permission_code) do nothing;

insert into role_permissions (role_id, permission_code)
select '00000000-0000-0000-0000-0000000000a1', permission_code from permissions
on conflict (role_id, permission_code) do nothing;
