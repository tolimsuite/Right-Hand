alter table voice_profiles add column voice_id text;
alter table voice_profiles
    add constraint chk_voice_profiles_voice_id
    check (voice_id is null or char_length(voice_id) between 1 and 128);
