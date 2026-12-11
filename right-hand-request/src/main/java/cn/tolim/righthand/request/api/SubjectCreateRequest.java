package cn.tolim.righthand.request.api;

import cn.tolim.righthand.domain.media.SubjectProfile;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SubjectCreateRequest(@NotBlank @Size(max = SubjectProfile.MAX_NAME_LENGTH) String name,
                                   @Size(min = 1, max = SubjectProfile.MAX_DESCRIPTION_LENGTH) String description,
                                   @Valid @Size(max = SubjectProfile.MAX_ASSETS)
                                   List<@NotBlank String> assetIds) {
}
