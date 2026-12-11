create table canvas_comments (
    comment_id uuid primary key,
    canvas_id uuid not null,
    node_id uuid,
    parent_id uuid,
    author_id text not null,
    body text not null,
    status text not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint chk_canvas_comments_status check (status in ('open', 'resolved')),
    constraint chk_canvas_comments_author_id check (char_length(author_id) between 1 and 128),
    constraint chk_canvas_comments_body check (char_length(body) between 1 and 4000),
    constraint fk_canvas_comments_canvas foreign key (canvas_id) references canvases (canvas_id)
        on delete cascade,
    constraint fk_canvas_comments_parent foreign key (parent_id) references canvas_comments (comment_id)
        on delete cascade
);

create index idx_canvas_comments_canvas_created on canvas_comments (canvas_id, created_at desc, comment_id desc);

create index idx_canvas_comments_canvas_node on canvas_comments (canvas_id, node_id, created_at desc);

create index idx_canvas_comments_parent_id on canvas_comments (parent_id);

create table canvas_node_media_versions (
    media_version_id uuid primary key,
    canvas_id uuid not null,
    node_id uuid not null,
    asset_id uuid not null,
    media_type text not null,
    version integer not null,
    created_by text,
    created_at timestamptz not null,
    constraint chk_canvas_node_media_versions_version check (version >= 1),
    constraint chk_canvas_node_media_versions_media_type check (char_length(media_type) between 1 and 120),
    constraint chk_canvas_node_media_versions_created_by check (created_by is null
        or char_length(created_by) between 1 and 128),
    constraint uq_canvas_node_media_versions_node_version unique (canvas_id, node_id, version),
    constraint fk_canvas_node_media_versions_canvas foreign key (canvas_id) references canvases (canvas_id)
        on delete cascade
);

create table canvas_templates (
    template_id uuid primary key,
    name text not null,
    description text,
    category text,
    document_title text,
    viewport jsonb not null default '{"x":0,"y":0,"zoom":1}'::jsonb,
    nodes jsonb not null default '[]'::jsonb,
    edges jsonb not null default '[]'::jsonb,
    created_at timestamptz not null,
    constraint chk_canvas_templates_name check (char_length(name) between 1 and 120),
    constraint chk_canvas_templates_description check (description is null
        or char_length(description) between 1 and 2000),
    constraint chk_canvas_templates_category check (category is null or char_length(category) between 1 and 64)
);

create index idx_canvas_templates_created_at on canvas_templates (created_at desc, template_id desc);
