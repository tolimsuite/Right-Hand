package cn.tolim.righthand.application.core.skill.service;

import cn.tolim.righthand.application.core.skill.dto.SkillPackageAdminRequests;
import cn.tolim.righthand.application.core.skill.vo.SkillAdminVO;
import cn.tolim.righthand.application.core.skill.vo.SkillPackageAdminVO;
import java.util.List;

public interface ISkillPackageAdminService {
    SkillPackageAdminVO.DraftDetail copyVersionToNewSkill(
            Long skillId, Long templateVersionId, Long operatorId, String operatorName);

    SkillPackageAdminVO.VersionPageResult listVersions(SkillPackageAdminRequests.VersionPageRequest request);

    SkillPackageAdminVO.VersionDetail getVersion(Long versionId);

    void assertIdentityScopeCompatible(Long skillId, String invocationScope, boolean allowDisabledMismatch);

    void assertCurrentVersionPublishable(Long skillId);

    void assertCurrentVersionRunnable(Long skillId, String targetVisibility);

    SkillAdminVO.PageResult<SkillPackageAdminVO.DependencySkillOption> listDependencyOptions(
            SkillPackageAdminRequests.DependencySkillPageRequest request);

    SkillAdminVO.PageResult<SkillPackageAdminVO.DependencyVersionOption> listDependencyVersionOptions(
            SkillPackageAdminRequests.DependencyVersionPageRequest request);

    List<SkillPackageAdminVO.DependencyLabel> listDependencyLabels(
            SkillPackageAdminRequests.DependencyLabelRequest request);

    SkillPackageAdminVO.DraftDetail getDraft(Long skillId, Long baseVersionId, Long operatorId);

    SkillPackageAdminVO.DraftDetail saveDraft(
            SkillPackageAdminRequests.DraftSaveRequest request, Long operatorId, String operatorName);

    SkillPackageAdminVO.ValidationResult validateDraft(SkillPackageAdminRequests.PackagePayload request);

    void discard(SkillPackageAdminRequests.DraftDiscardRequest request, Long operatorId, String operatorName);

    SkillPackageAdminVO.VersionDetail publish(
            SkillPackageAdminRequests.DraftPublishRequest request, Long operatorId, String operatorName);

    void activate(SkillPackageAdminRequests.VersionActivateRequest request, Long operatorId, String operatorName);
}
