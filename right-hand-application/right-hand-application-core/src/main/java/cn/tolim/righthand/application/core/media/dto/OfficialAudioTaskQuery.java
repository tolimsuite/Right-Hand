package cn.tolim.righthand.application.core.media.dto;

public record OfficialAudioTaskQuery(
        @jakarta.validation.constraints.NotNull(message = "任务编号必填")
        @jakarta.validation.constraints.Min(value = 1, message = "任务编号无效")
        Long taskId) {}
