alter table tasks drop constraint chk_tasks_status;
alter table tasks add constraint chk_tasks_status check (status in ('PENDING','RUNNING','RETRYING','SUCCEEDED','FAILED','CANCELLED'));
