package cn.tolim.righthand.plugin.profile;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.media.VoiceProfile;
import cn.tolim.righthand.domain.media.VoiceProfileRepository;
import cn.tolim.righthand.domain.media.VoiceProfileStatus;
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

class VoiceProfileServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");

    private final Profiles profiles = new Profiles();
    private final MemoryAssets assets = new MemoryAssets();
    private final VoiceProfileService service = new VoiceProfileService(profiles, assets,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void createDefaultsToReadyWithoutASampleAsset() {
        VoiceProfile profile = service.create("Narrator", "openai", "tts-1", null, null, null);

        assertEquals("Narrator", profile.name());
        assertEquals("openai", profile.provider());
        assertEquals("tts-1", profile.model());
        assertNull(profile.sampleAssetId());
        assertEquals(VoiceProfileStatus.READY, profile.status());
        assertEquals(NOW, profile.createdAt());
        assertEquals(Optional.of(profile), profiles.findById(profile.voiceProfileId()));
    }

    @Test
    void createStoresAKnownSampleAssetAndExplicitStatus() {
        Id sampleAssetId = storeAsset();

        VoiceProfile profile = service.create("Narrator", "openai", "tts-1", null, sampleAssetId,
                VoiceProfileStatus.PENDING);

        assertEquals(sampleAssetId, profile.sampleAssetId());
        assertEquals(VoiceProfileStatus.PENDING, profile.status());
    }

    @Test
    void createRejectsAnUnknownSampleAsset() {
        BizException exception = assertThrows(BizException.class,
                () -> service.create("Narrator", "openai", "tts-1", null, Id.generate(), null));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
        assertEquals(0, profiles.count());
    }

    @Test
    void createRejectsInvalidMetadata() {
        BizException exception = assertThrows(BizException.class,
                () -> service.create(" ", "openai", "tts-1", null, null, null));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void listReturnsTheRequestedPageWithMetadata() {
        service.create("First", "openai", "tts-1", null, null, null);
        service.create("Second", "openai", "tts-1", null, null, null);
        service.create("Third", "openai", "tts-1", null, null, null);

        PageResponse<VoiceProfile> firstPage = service.list(PageRequest.of(0, 2));
        PageResponse<VoiceProfile> secondPage = service.list(PageRequest.of(1, 2));

        assertEquals(2, firstPage.items().size());
        assertEquals(3, firstPage.total());
        assertTrue(firstPage.hasNext());
        assertEquals(1, secondPage.items().size());
        assertEquals(3, secondPage.total());
        assertFalse(secondPage.hasNext());
    }

    @Test
    void findReturnsTheStoredProfile() {
        VoiceProfile profile = service.create("Narrator", "openai", "tts-1", null, null, null);

        assertEquals(profile, service.find(profile.voiceProfileId()));
    }

    @Test
    void findRejectsAnUnknownProfile() {
        BizException exception = assertThrows(BizException.class, () -> service.find(Id.generate()));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
    }

    @Test
    void deleteRemovesTheProfile() {
        VoiceProfile profile = service.create("Narrator", "openai", "tts-1", null, null, null);

        service.delete(profile.voiceProfileId());

        assertEquals(0, profiles.count());
        assertEquals(Optional.empty(), profiles.findById(profile.voiceProfileId()));
    }

    @Test
    void deleteRejectsAnUnknownProfile() {
        BizException exception = assertThrows(BizException.class, () -> service.delete(Id.generate()));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
    }

    private Id storeAsset() {
        Id assetId = Id.generate();
        assets.save(new MediaAsset(assetId, null, null, "memory://assets/" + assetId.value(), "audio/wav", 10L,
                null, null, 1000L, null, NOW));
        return assetId;
    }

    private static final class Profiles implements VoiceProfileRepository {

        private final Map<Id, VoiceProfile> profiles = new LinkedHashMap<>();

        @Override
        public void save(VoiceProfile profile) {
            profiles.put(profile.voiceProfileId(), profile);
        }

        @Override
        public Optional<VoiceProfile> findById(Id voiceProfileId) {
            return Optional.ofNullable(profiles.get(voiceProfileId));
        }

        @Override
        public List<VoiceProfile> findAll(int limit, int offset) {
            List<VoiceProfile> sorted = new ArrayList<>(profiles.values());
            sorted.sort(Comparator.comparing(VoiceProfile::createdAt)
                    .thenComparing(profile -> profile.voiceProfileId().value())
                    .reversed());
            return sorted.stream().skip(offset).limit(limit).toList();
        }

        @Override
        public long count() {
            return profiles.size();
        }

        @Override
        public boolean delete(Id voiceProfileId) {
            return profiles.remove(voiceProfileId) != null;
        }
    }
}
