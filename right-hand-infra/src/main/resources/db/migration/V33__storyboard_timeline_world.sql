create table storyboards (
    storyboard_id uuid primary key,
    canvas_id uuid not null,
    title text not null,
    status text not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint fk_storyboards_canvas foreign key (canvas_id) references canvases (canvas_id)
        on delete cascade,
    constraint chk_storyboards_status check (status in ('draft', 'active', 'archived'))
);

create index idx_storyboards_canvas_created_at on storyboards (canvas_id, created_at desc, storyboard_id desc);

create table storyboard_scenes (
    scene_id uuid primary key,
    storyboard_id uuid not null,
    ordinal integer not null,
    title text not null,
    summary text,
    shot_json jsonb not null default '{}'::jsonb,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint fk_storyboard_scenes_storyboard foreign key (storyboard_id)
        references storyboards (storyboard_id) on delete cascade,
    constraint chk_storyboard_scenes_ordinal check (ordinal >= 0)
);

create index idx_storyboard_scenes_storyboard_ordinal on storyboard_scenes (storyboard_id, ordinal, scene_id);

create table storyboard_shots (
    shot_id uuid primary key,
    scene_id uuid not null,
    ordinal integer not null,
    prompt text,
    duration_ms bigint not null default 0,
    reference_asset_id uuid,
    reference_uri text,
    status text not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint fk_storyboard_shots_scene foreign key (scene_id) references storyboard_scenes (scene_id)
        on delete cascade,
    constraint fk_storyboard_shots_reference_asset foreign key (reference_asset_id)
        references media_assets (asset_id) on delete set null,
    constraint chk_storyboard_shots_ordinal check (ordinal >= 0),
    constraint chk_storyboard_shots_duration check (duration_ms >= 0),
    constraint chk_storyboard_shots_status check (status in ('draft', 'ready', 'failed'))
);

create index idx_storyboard_shots_scene_ordinal on storyboard_shots (scene_id, ordinal, shot_id);

create index idx_storyboard_shots_reference_asset_id on storyboard_shots (reference_asset_id);

create table world_scenes (
    world_scene_id uuid primary key,
    canvas_id uuid not null,
    name text not null,
    scene_json jsonb not null default '{}'::jsonb,
    storyboard_scene_id uuid,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint fk_world_scenes_canvas foreign key (canvas_id) references canvases (canvas_id)
        on delete cascade,
    constraint fk_world_scenes_storyboard_scene foreign key (storyboard_scene_id)
        references storyboard_scenes (scene_id) on delete set null
);

create index idx_world_scenes_canvas_created_at on world_scenes (canvas_id, created_at desc, world_scene_id desc);

create index idx_world_scenes_storyboard_scene_id on world_scenes (storyboard_scene_id);

create table timeline_tracks (
    track_id uuid primary key,
    canvas_id uuid not null,
    track_type text not null,
    ordinal integer not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint fk_timeline_tracks_canvas foreign key (canvas_id) references canvases (canvas_id)
        on delete cascade,
    constraint chk_timeline_tracks_type check (track_type in ('video', 'audio', 'subtitle')),
    constraint chk_timeline_tracks_ordinal check (ordinal >= 0)
);

create index idx_timeline_tracks_canvas_ordinal on timeline_tracks (canvas_id, ordinal, track_id);

create table timeline_clips (
    clip_id uuid primary key,
    track_id uuid not null,
    asset_id uuid,
    start_ms bigint not null,
    end_ms bigint not null,
    offset_ms bigint not null default 0,
    subtitle_text text,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint fk_timeline_clips_track foreign key (track_id) references timeline_tracks (track_id)
        on delete cascade,
    constraint fk_timeline_clips_asset foreign key (asset_id) references media_assets (asset_id)
        on delete set null,
    constraint chk_timeline_clips_span check (start_ms >= 0 and end_ms > start_ms),
    constraint chk_timeline_clips_offset check (offset_ms >= 0)
);

create index idx_timeline_clips_track_start on timeline_clips (track_id, start_ms, clip_id);

create index idx_timeline_clips_asset_id on timeline_clips (asset_id);
