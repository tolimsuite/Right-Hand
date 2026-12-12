alter table tasks validate constraint fk_tasks_canvas;
alter table canvas_shares validate constraint fk_canvas_shares_canvas;
alter table media_assets validate constraint fk_media_assets_task;
alter table media_assets validate constraint fk_media_assets_canvas;
