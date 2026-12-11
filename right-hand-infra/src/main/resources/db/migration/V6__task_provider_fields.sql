alter table tasks add column provider_id text;

alter table tasks add column model_id text;

alter table tasks add constraint chk_tasks_provider_id check (provider_id is null or provider_id ~ '\S');

alter table tasks add constraint chk_tasks_model_id check (model_id is null or model_id ~ '\S');
