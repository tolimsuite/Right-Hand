package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record SubjectProfile(Id subjectProfileId, String name, String description, List<Id> assetIds,
                             Instant createdAt) {

    public static final int MAX_NAME_LENGTH = 120;
    public static final int MAX_DESCRIPTION_LENGTH = 2000;
    public static final int MAX_ASSETS = 32;

    public SubjectProfile {
        Validate.notNull(subjectProfileId, "subjectProfileId");
        Validate.notBlank(name, "name");
        Validate.lengthBetween(name, "name", 1, MAX_NAME_LENGTH);
        if (description != null) {
            Validate.lengthBetween(description, "description", 1, MAX_DESCRIPTION_LENGTH);
        }
        Validate.notNull(assetIds, "assetIds");
        Validate.isTrue(assetIds.size() <= MAX_ASSETS, CommunalErrorCode.INVALID_ARGUMENT, "assetIds");
        for (Id assetId : assetIds) {
            Validate.notNull(assetId, "assetIds");
        }
        Set<Id> unique = new LinkedHashSet<>(assetIds);
        Validate.isTrue(unique.size() == assetIds.size(), CommunalErrorCode.INVALID_ARGUMENT, "assetIds");
        assetIds = List.copyOf(assetIds);
        Validate.notNull(createdAt, "createdAt");
    }
}
