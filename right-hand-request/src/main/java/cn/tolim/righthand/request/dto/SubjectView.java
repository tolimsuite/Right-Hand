package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.media.SubjectProfile;

import java.util.List;

public record SubjectView(String subjectProfileId, String name, String description, List<String> assetIds,
                          String createdAt) {

    public static SubjectView of(SubjectProfile profile) {
        return new SubjectView(profile.subjectProfileId().value(), profile.name(), profile.description(),
                profile.assetIds().stream().map(assetId -> assetId.value()).toList(),
                profile.createdAt().toString());
    }
}
