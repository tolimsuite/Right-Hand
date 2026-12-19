package cn.tolim.righthand.application.core.skill.service;

import cn.tolim.righthand.application.core.platform.domain.dto.OssUploadResponse;
import cn.tolim.righthand.application.core.skill.dto.SkillAdminRequests;
import cn.tolim.righthand.application.core.skill.vo.SkillAdminVO;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface ISkillAdminService {
    SkillAdminVO.SkillSummary createSkill(
            SkillAdminRequests.CreateRequest request, Long operatorId, String operatorName, boolean platform);

    SkillAdminVO.PageResult<SkillAdminVO.SkillSummary> pageSkills(SkillAdminRequests.PageRequest request);

    void updateIdentity(SkillAdminRequests.IdentitySaveRequest request, Long operatorId, String operatorName);

    void updateOwnedIdentity(SkillAdminRequests.IdentitySaveRequest request, Long ownerUserId, String operatorName);

    void updateStatus(SkillAdminRequests.StatusRequest request, Long operatorId, String operatorName);

    void deleteSkill(Long id, Long operatorId, String operatorName);

    void restoreSkill(Long id, Long operatorId, String operatorName);

    SkillAdminVO.PublicationSettings publicationSettings();

    void updatePublicationSettings(
            SkillAdminRequests.PublicationSettingsRequest request, Long operatorId, String operatorName);

    void moderateUnpublish(SkillAdminRequests.ModerateUnpublishRequest request, Long operatorId, String operatorName);

    OssUploadResponse uploadCover(
            Long skillId, MultipartFile file, Long operatorId, String operatorName, boolean platformAdmin);

    List<SkillAdminVO.TextModelOption> listTextModelOptions();

    SkillAdminVO.PageResult<SkillAdminVO.RunSummary> pageRuns(SkillAdminRequests.RunPageRequest request);

    SkillAdminVO.RunItem getRun(Long runId);
}
