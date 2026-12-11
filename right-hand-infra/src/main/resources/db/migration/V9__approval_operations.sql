alter table agent_approvals add column operations jsonb not null default '[]'::jsonb;
