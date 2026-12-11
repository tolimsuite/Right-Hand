create table voice_profiles (
    voice_profile_id uuid primary key,
    name text not null,
    provider text not null,
    model text not null,
    sample_asset_id uuid,
    status text not null,
    created_at timestamptz not null,
    constraint chk_voice_profiles_name check (char_length(name) between 1 and 120),
    constraint chk_voice_profiles_provider check (char_length(provider) between 1 and 64),
    constraint chk_voice_profiles_model check (char_length(model) between 1 and 120),
    constraint chk_voice_profiles_status check (status in ('READY', 'PENDING', 'DISABLED')),
    constraint fk_voice_profiles_sample_asset foreign key (sample_asset_id) references media_assets (asset_id)
        on delete set null
);

create index idx_voice_profiles_created_at on voice_profiles (created_at desc, voice_profile_id desc);

create index idx_voice_profiles_sample_asset_id on voice_profiles (sample_asset_id);

create table subject_profiles (
    subject_profile_id uuid primary key,
    name text not null,
    description text,
    created_at timestamptz not null,
    constraint chk_subject_profiles_name check (char_length(name) between 1 and 120),
    constraint chk_subject_profiles_description check (description is null
        or char_length(description) between 1 and 2000)
);

create index idx_subject_profiles_created_at on subject_profiles (created_at desc, subject_profile_id desc);

create table subject_profile_assets (
    subject_profile_id uuid not null,
    asset_id uuid not null,
    position integer not null,
    primary key (subject_profile_id, asset_id),
    constraint chk_subject_profile_assets_position check (position >= 0),
    constraint uq_subject_profile_assets_position unique (subject_profile_id, position),
    constraint fk_subject_profile_assets_subject foreign key (subject_profile_id)
        references subject_profiles (subject_profile_id) on delete cascade,
    constraint fk_subject_profile_assets_asset foreign key (asset_id)
        references media_assets (asset_id) on delete cascade
);

create index idx_subject_profile_assets_asset_id on subject_profile_assets (asset_id);
