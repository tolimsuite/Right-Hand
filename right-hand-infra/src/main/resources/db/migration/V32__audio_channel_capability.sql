alter table channel_models drop constraint chk_channel_models_capability;

alter table channel_models add constraint chk_channel_models_capability
    check (capability in ('llm', 'image', 'video', 'audio', 'embedding'));
