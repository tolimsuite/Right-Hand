package cn.tolim.righthand.plugin.profile;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.media.SubjectProfile;
import cn.tolim.righthand.domain.media.SubjectProfileRepository;
import cn.tolim.righthand.plugin.support.MemoryAssets;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SubjectProfileServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");

    private final Profiles profiles = new Profiles();
    private final MemoryAssets assets = new MemoryAssets();
    private final SubjectProfileService service = new SubjectProfileService(profiles, assets,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void createStoresTheReferenceAssetsInOrder() {
        Id first = storeAsset();
        Id second = storeAsset();

        SubjectProfile profile = service.create("Hero", "A recurring hero", List.of(first, second));

        assertEquals("Hero", profile.name());
        assertEquals("A recurring hero", profile.description());
        assertEquals(List.of(first, second), profile.assetIds());
        assertEquals(NOW, profile.createdAt());
        assertEquals(Optional.of(profile), profiles.findById(profile.subjectProfileId()));
    }

    @Test
    void createAcceptsNoReferencesAndNoDescription() {
        SubjectProfile profile = service.create("Hero", null, List.of());

        assertNull(profile.description());
        assertEquals(List.of(), profile.assetIds());
    }

    @Test
    void createRejectsAnUnknownReferenceAsset() {
        Id known = storeAsset();

        BizException exception = assertThrows(BizException.class,
                () -> service.create("Hero", null, List.of(known, Id.generate())));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
        assertEquals(0, profiles.count());
    }

    @Test
    void createRejectsInvalidMetadata() {
        BizException exception = assertThrows(BizException.class,
                () -> service.create(" ", null, List.of()));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void createRejectsDuplicateReferences() {
        Id assetId = storeAsset();

        BizException exception = assertThrows(BizException.class,
                () -> service.create("Hero", null, List.of(assetId, assetId)));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void listReturnsTheRequestedPageWithMetadata() {
        service.create("First", null, List.of());
        service.create("Second", null, List.of());
        service.create("Third", null, List.of());

        PageResponse<SubjectProfile> firstPage = service.list(PageRequest.of(0, 2));
        PageResponse<SubjectProfile> secondPage = service.list(PageRequest.of(1, 2));

        assertEquals(2, firstPage.items().size());
        assertEquals(3, firstPage.total());
        assertTrue(firstPage.hasNext());
        assertEquals(1, secondPage.items().size());
        assertFalse(secondPage.hasNext());
    }

    @Test
    void findReturnsTheStoredProfile() {
        SubjectProfile profile = service.create("Hero", null, List.of());

        assertEquals(profile, service.find(profile.subjectProfileId()));
    }

    @Test
    void findRejectsAnUnknownProfile() {
        BizException exception = assertThrows(BizException.class, () -> service.find(Id.generate()));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
    }

    @Test
    void deleteRemovesTheProfile() {
        SubjectProfile profile = service.create("Hero", null, List.of());

        service.delete(profile.subjectProfileId());

        assertEquals(0, profiles.count());
        assertEquals(Optional.empty(), profiles.findById(profile.subjectProfileId()));
    }

    @Test
    void deleteRejectsAnUnknownProfile() {
        BizException exception = assertThrows(BizException.class, () -> service.delete(Id.generate()));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
    }

    private Id storeAsset() {
        Id assetId = Id.generate();
        assets.save(new MediaAsset(assetId, null, null, "memory://assets/" + assetId.value(), "image/png", 10L,
                1, 1, null, null, NOW));
        return assetId;
    }

    private static final class Profiles implements SubjectProfileRepository {

        private final Map<Id, SubjectProfile> profiles = new LinkedHashMap<>();

        @Override
        public void save(SubjectProfile profile) {
            profiles.put(profile.subjectProfileId(), profile);
        }

        @Override
        public Optional<SubjectProfile> findById(Id subjectProfileId) {
            return Optional.ofNullable(profiles.get(subjectProfileId));
        }

        @Override
        public List<SubjectProfile> findAll(int limit, int offset) {
            List<SubjectProfile> sorted = new ArrayList<>(profiles.values());
            sorted.sort(Comparator.comparing(SubjectProfile::createdAt)
                    .thenComparing(profile -> profile.subjectProfileId().value())
                    .reversed());
            return sorted.stream().skip(offset).limit(limit).toList();
        }

        @Override
        public long count() {
            return profiles.size();
        }

        @Override
        public boolean delete(Id subjectProfileId) {
            return profiles.remove(subjectProfileId) != null;
        }
    }
}
