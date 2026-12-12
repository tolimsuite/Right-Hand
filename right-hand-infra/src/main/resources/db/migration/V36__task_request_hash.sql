alter table tasks add column request_hash varchar(64);

create unique index uq_tasks_canvas_request_hash
    on tasks (canvas_id, request_hash)
    where status in ('PENDING', 'RUNNING', 'RETRYING') and request_hash is not null;
