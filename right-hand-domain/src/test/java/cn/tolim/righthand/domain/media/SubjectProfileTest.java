package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SubjectProfileTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");

    @Test
    void keepsTheReferenceAssetsInOrder() {
        Id subjectProfileId = Id.generate();
        Id first = Id.generate();
        Id second = Id.generate();

        SubjectProfile profile = new SubjectProfile(subjectProfileId, "Hero", "A recurring hero", List.of(first, second),
                CREATED_AT);

        assertEquals(subjectProfileId, profile.subjectProfileId());
        assertEquals("Hero", profile.name());
        assertEquals("A recurring hero", profile.description());
        assertEquals(List.of(first, second), profile.assetIds());
        assertEquals(CREATED_AT, profile.createdAt());
    }

    @Test
    void acceptsAbsentDescriptionAndEmptyAssets() {
        SubjectProfile profile = new SubjectProfile(Id.generate(), "Hero", null, List.of(), CREATED_AT);

        assertNull(profile.description());
        assertEquals(List.of(), profile.assetIds());
    }

    @Test
    void copiesTheAssetListDefensively() {
        List<Id> assetIds = new ArrayList<>(List.of(Id.generate()));

        SubjectProfile profile = new SubjectProfile(Id.generate(), "Hero", null, assetIds, CREATED_AT);
        assetIds.add(Id.generate());

        assertEquals(1, profile.assetIds().size());
        assertThrows(UnsupportedOperationException.class, () -> profile.assetIds().add(Id.generate()));
    }

    @Test
    void rejectsMissingMandatoryFields() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SubjectProfile(null, "Hero", null, List.of(), CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SubjectProfile(Id.generate(), " ", null, List.of(), CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SubjectProfile(Id.generate(), "Hero", null, null, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SubjectProfile(Id.generate(), "Hero", null, List.of(), null)).errorCode());
    }

    @Test
    void rejectsOverlongText() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SubjectProfile(Id.generate(), "n".repeat(121), null, List.of(), CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SubjectProfile(Id.generate(), "Hero", "", List.of(), CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SubjectProfile(Id.generate(), "Hero", "d".repeat(2001), List.of(), CREATED_AT))
                .errorCode());
    }

    @Test
    void rejectsNullDuplicateAndTooManyAssets() {
        Id assetId = Id.generate();
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SubjectProfile(Id.generate(), "Hero", null, Collections.singletonList(null),
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SubjectProfile(Id.generate(), "Hero", null, List.of(assetId, assetId), CREATED_AT))
                .errorCode());
        List<Id> tooMany = IntStream.range(0, 33).mapToObj(index -> Id.generate()).toList();
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SubjectProfile(Id.generate(), "Hero", null, tooMany, CREATED_AT)).errorCode());
    }
}
