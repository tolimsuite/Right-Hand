alter table canvas_edit_leases add column token text;

create unique index uq_canvas_edit_leases_token on canvas_edit_leases (token);
