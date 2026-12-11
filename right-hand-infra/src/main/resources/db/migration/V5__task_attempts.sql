alter table tasks add column attempt_count integer not null default 0;

alter table tasks add constraint chk_tasks_attempt_count check (attempt_count >= 0);
