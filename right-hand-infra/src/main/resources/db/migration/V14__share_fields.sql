alter table canvas_shares
    add column fields text[] not null default '{title,viewport,nodes,edges}';

alter table canvas_shares
    add constraint chk_canvas_shares_fields
        check (cardinality(fields) > 0
            and fields <@ array['title', 'viewport', 'nodes', 'edges']::text[]);
