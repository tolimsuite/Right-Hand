package cn.tolim.righthand.request.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record PresenceUpdateRequest(@NotBlank @Size(max = 128) String participantId,
                                    @Size(min = 1, max = 80) String displayName,
                                    @Valid CursorDto cursor,
                                    @Size(max = 32) List<@NotBlank String> selectedNodeIds) {

    public record CursorDto(@NotNull Double x, @NotNull Double y) {
    }
}
