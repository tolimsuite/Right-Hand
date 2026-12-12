package cn.tolim.righthand.plugin.profile;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.media.VoiceProfile;
import cn.tolim.righthand.domain.media.VoiceProfileRepository;
import cn.tolim.righthand.domain.media.VoiceProfileStatus;

import java.time.Clock;

public final class VoiceProfileService {

    private final VoiceProfileRepository voiceProfileRepository;
    private final AssetRepository assetRepository;
    private final Clock clock;

    public VoiceProfileService(VoiceProfileRepository voiceProfileRepository, AssetRepository assetRepository,
                               Clock clock) {
        this.voiceProfileRepository = Validate.notNull(voiceProfileRepository, "voiceProfileRepository");
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public VoiceProfile create(String name, String provider, String model, String voiceId, Id sampleAssetId,
                               VoiceProfileStatus status) {
        if (sampleAssetId != null) {
            requireAsset(sampleAssetId);
        }
        VoiceProfile profile = new VoiceProfile(Id.generate(), name, provider, model, voiceId, sampleAssetId,
                status == null ? VoiceProfileStatus.READY : status, clock.instant());
        voiceProfileRepository.save(profile);
        return profile;
    }

    public PageResponse<VoiceProfile> list(PageRequest page) {
        Validate.notNull(page, "page");
        return PageResponse.of(voiceProfileRepository.findAll(page.size(), (int) page.offset()),
                voiceProfileRepository.count(), page);
    }

    public VoiceProfile find(Id voiceProfileId) {
        Validate.notNull(voiceProfileId, "voiceProfileId");
        return voiceProfileRepository.findById(voiceProfileId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, voiceProfileId.value()));
    }

    public void delete(Id voiceProfileId) {
        Validate.notNull(voiceProfileId, "voiceProfileId");
        Validate.isTrue(voiceProfileRepository.delete(voiceProfileId),
                CommunalErrorCode.NOT_FOUND, voiceProfileId.value());
    }

    private void requireAsset(Id assetId) {
        assetRepository.findById(assetId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, assetId.value()));
    }
}
