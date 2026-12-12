alter table tasks add constraint fk_tasks_canvas foreign key (canvas_id) references canvases (canvas_id)
    on delete cascade not valid;

alter table canvas_shares add constraint fk_canvas_shares_canvas foreign key (canvas_id)
    references canvases (canvas_id) on delete cascade not valid;

alter table media_assets add constraint fk_media_assets_task foreign key (task_id) references tasks (task_id)
    on delete set null not valid;

alter table media_assets add constraint fk_media_assets_canvas foreign key (canvas_id)
    references canvases (canvas_id) on delete set null not valid;
