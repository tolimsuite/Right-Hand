package cn.tolim.righthand.plugin.profile;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.media.SubjectProfile;
import cn.tolim.righthand.domain.media.SubjectProfileRepository;

import java.time.Clock;
import java.util.List;

public final class SubjectProfileService {

    private final SubjectProfileRepository subjectProfileRepository;
    private final AssetRepository assetRepository;
    private final Clock clock;

    public SubjectProfileService(SubjectProfileRepository subjectProfileRepository,
                                 AssetRepository assetRepository, Clock clock) {
        this.subjectProfileRepository = Validate.notNull(subjectProfileRepository, "subjectProfileRepository");
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public SubjectProfile create(String name, String description, List<Id> assetIds) {
        Validate.notNull(assetIds, "assetIds");
        for (Id assetId : assetIds) {
            requireAsset(assetId);
        }
        SubjectProfile profile = new SubjectProfile(Id.generate(), name, description, assetIds, clock.instant());
        subjectProfileRepository.save(profile);
        return profile;
    }

    public PageResponse<SubjectProfile> list(PageRequest page) {
        Validate.notNull(page, "page");
        return PageResponse.of(subjectProfileRepository.findAll(page.size(), (int) page.offset()),
                subjectProfileRepository.count(), page);
    }

    public SubjectProfile find(Id subjectProfileId) {
        Validate.notNull(subjectProfileId, "subjectProfileId");
        return subjectProfileRepository.findById(subjectProfileId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, subjectProfileId.value()));
    }

    public void delete(Id subjectProfileId) {
        Validate.notNull(subjectProfileId, "subjectProfileId");
        Validate.isTrue(subjectProfileRepository.delete(subjectProfileId),
                CommunalErrorCode.NOT_FOUND, subjectProfileId.value());
    }

    private void requireAsset(Id assetId) {
        assetRepository.findById(assetId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, assetId.value()));
    }
}
