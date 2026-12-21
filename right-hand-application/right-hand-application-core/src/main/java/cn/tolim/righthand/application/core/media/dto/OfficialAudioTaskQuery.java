package cn.tolim.righthand.application.core.media.dto;

public record OfficialAudioTaskQuery(
        @jakarta.validation.constraints.NotNull(
                message = "{validation.application_core.media.dto.official_audio_task_query.1}")
        @jakarta.validation.constraints.Min(
                value = 1,
                message = "{validation.application_core.media.dto.official_audio_task_query.2}")
        Long taskId) {}
