package cn.tolim.righthand.mgt.skill;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.runtime.dto.GenericRuntimeRequests;
import cn.tolim.righthand.application.core.runtime.service.GenericRuntimeService;
import cn.tolim.righthand.application.core.skill.dto.SkillAdminRequests;
import cn.tolim.righthand.application.core.skill.dto.SkillPackageAdminRequests;
import cn.tolim.righthand.application.core.skill.service.ISkillAdminService;
import cn.tolim.righthand.application.core.skill.service.ISkillPackageAdminService;
import cn.tolim.righthand.application.core.skill.vo.SkillAdminVO;
import cn.tolim.righthand.application.core.skill.vo.SkillPackageAdminVO;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(API_PATH + "/skill")
@RequiredArgsConstructor
@Tag(name = "Skill management")
public class RightHandSkillAdminController {

    private final ISkillAdminService skillAdminService;
    private final ISkillPackageAdminService skillPackageAdminService;
    private final GenericRuntimeService runtime;

    @PreAuthorize("@ss.hasPermi('right-hand:skill:edit')")
    @PostMapping("/draft/try-run")
    public AjaxResult tryDraft(@Valid @RequestBody GenericRuntimeRequests.DraftTryRun request) {
        return AjaxResult.success(
                runtime.tryDraft(request, "SKILL", SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:run:list')")
    @PostMapping("/runtime-run/list")
    public AjaxResult runtimeRuns(@Valid @RequestBody(required = false) GenericRuntimeRequests.SkillRunPage request) {
        var page = runtime.adminSkillRuns(request);
        AjaxResult result = AjaxResult.success();
        result.put("total", page.getTotal());
        result.put("data", page.getRecords());
        return result;
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:run:query')")
    @PostMapping("/runtime-run/detail")
    public AjaxResult runtimeRun(@Valid @RequestBody GenericRuntimeRequests.RunId request) {
        return AjaxResult.success(runtime.adminRun(request.getRunId()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:edit')")
    @PostMapping("/create")
    @Operation(
            summary = "Create a stable Skill identity",
            description =
                    "skillCode is a 2-64 character snake_case code that starts with a lowercase letter and contains only lowercase letters, digits, and underscores")
    public AjaxResult create(@Valid @RequestBody SkillAdminRequests.CreateRequest request) {
        return AjaxResult.success(
                skillAdminService.createSkill(request, SecurityUtils.getUserId(), SecurityUtils.getUsername(), true));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:list')")
    @PostMapping("/list")
    @Operation(summary = "Paginates Skill summaries")
    public AjaxResult list(@Valid @RequestBody(required = false) SkillAdminRequests.PageRequest request) {
        return page(skillAdminService.pageSkills(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query') and @ss.hasPermi('right-hand:skill:edit')")
    @Log(title = "Skill 稳定身份", businessType = BusinessType.UPDATE)
    @PostMapping("/identity/edit")
    @Operation(
            summary = "Saves the stable Skill identity",
            description =
                    "Updates only the name, description, icon, and master switch; does not transfer or modify version package contents")
    public AjaxResult editIdentity(@Valid @RequestBody SkillAdminRequests.IdentitySaveRequest request) {
        skillAdminService.updateIdentity(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:edit')")
    @Log(title = "Skill 状态", businessType = BusinessType.UPDATE)
    @PostMapping("/status")
    @Operation(summary = "Enables or disables a Skill")
    public AjaxResult status(@Valid @RequestBody SkillAdminRequests.StatusRequest request) {
        skillAdminService.updateStatus(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:remove')")
    @Log(title = "Skill", businessType = BusinessType.DELETE)
    @PostMapping("/remove")
    @Operation(summary = "Soft-deletes a Skill")
    public AjaxResult remove(@Valid @RequestBody SkillAdminRequests.DetailRequest request) {
        skillAdminService.deleteSkill(request.getId(), SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:restore')")
    @Log(title = "Skill 恢复", businessType = BusinessType.UPDATE)
    @PostMapping("/restore")
    @Operation(
            summary = "Restores a deleted Skill",
            description = "After restoration, it remains disabled and must be manually confirmed before being enabled")
    public AjaxResult restore(@Valid @RequestBody SkillAdminRequests.DetailRequest request) {
        skillAdminService.restoreSkill(request.getId(), SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query')")
    @PostMapping("/publication/settings")
    @Operation(summary = "Queries the user Skill's public configuration")
    public AjaxResult publicationSettings(@RequestBody(required = false) SkillAdminRequests.EmptyRequest request) {
        return AjaxResult.success(skillAdminService.publicationSettings());
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:edit')")
    @Log(title = "Skill 公开配置", businessType = BusinessType.UPDATE)
    @PostMapping("/publication/settings/save")
    @Operation(
            summary = "Saves the public configuration of a user Skill",
            description =
                    "When disabled, only blocks new publication and republication; does not affect reading existing public Skills")
    public AjaxResult savePublicationSettings(
            @Valid @RequestBody SkillAdminRequests.PublicationSettingsRequest request) {
        skillAdminService.updatePublicationSettings(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:edit')")
    @Log(title = "Skill 撤回公开", businessType = BusinessType.UPDATE)
    @PostMapping("/moderation/unpublish")
    @Operation(summary = "Withdraws the user's public Skill back to private")
    public AjaxResult moderateUnpublish(@Valid @RequestBody SkillAdminRequests.ModerateUnpublishRequest request) {
        skillAdminService.moderateUnpublish(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:edit')")
    @Log(title = "Skill 封面", businessType = BusinessType.INSERT)
    @PostMapping("/cover/upload")
    @Operation(summary = "Uploads a Skill cover to object storage")
    public AjaxResult uploadCover(@RequestParam("skillId") Long skillId, @RequestParam("file") MultipartFile file) {
        return AjaxResult.success(skillAdminService.uploadCover(
                skillId, file, SecurityUtils.getUserId(), SecurityUtils.getUsername(), true));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query')")
    @PostMapping("/model/options")
    @Operation(
            summary = "Queries selectable text models",
            description =
                    "Returns the model code, name, Logo, provider, enabled/disabled status, structured capabilities, and pricing; disabled legacy references remain recognizable but cannot be selected for new use")
    public AjaxResult modelOptions(@RequestBody(required = false) SkillAdminRequests.EmptyRequest request) {
        return AjaxResult.success(skillAdminService.listTextModelOptions());
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query')")
    @PostMapping("/version/list")
    @Operation(summary = "Lists immutable Skill versions")
    public AjaxResult versions(@Valid @RequestBody SkillPackageAdminRequests.VersionPageRequest request) {
        SkillPackageAdminVO.VersionPageResult versionPage = skillPackageAdminService.listVersions(request);
        AjaxResult result = page(versionPage);
        result.put("currentVersionId", versionPage.getCurrentVersionId());
        return result;
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query')")
    @PostMapping("/version/detail")
    @Operation(summary = "Queries immutable Skill version details")
    public AjaxResult versionDetail(@Valid @RequestBody SkillPackageAdminRequests.VersionRequest request) {
        return AjaxResult.success(skillPackageAdminService.getVersion(request.getId()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query')")
    @PostMapping("/dependency/options")
    @Operation(summary = "Paginated query of pinnable child Skills")
    public AjaxResult dependencyOptions(
            @Valid @RequestBody SkillPackageAdminRequests.DependencySkillPageRequest request) {
        return page(skillPackageAdminService.listDependencyOptions(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query')")
    @PostMapping("/dependency/version/options")
    @Operation(summary = "Paginated query of pinnable sub-Skill versions")
    public AjaxResult dependencyVersionOptions(
            @Valid @RequestBody SkillPackageAdminRequests.DependencyVersionPageRequest request) {
        return page(skillPackageAdminService.listDependencyVersionOptions(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query')")
    @PostMapping("/dependency/labels")
    @Operation(summary = "Batch queries version tags of the selected sub-Skills")
    public AjaxResult dependencyLabels(@Valid @RequestBody SkillPackageAdminRequests.DependencyLabelRequest request) {
        return AjaxResult.success(skillPackageAdminService.listDependencyLabels(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query')")
    @PostMapping("/draft/detail")
    @Operation(
            summary = "Queries the current administrator's Skill draft",
            description =
                    "When no draft exists, returns a read-only seed based on the current version; when no current version exists, creates a draft under the stable identity without writing to the database")
    public AjaxResult draftDetail(@Valid @RequestBody SkillPackageAdminRequests.DraftRequest request) {
        return AjaxResult.success(skillPackageAdminService.getDraft(
                request.getSkillId(), request.getBaseVersionId(), SecurityUtils.getUserId()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query') and @ss.hasPermi('right-hand:skill:edit')")
    @Log(title = "Skill 草稿", businessType = BusinessType.UPDATE, isSaveRequestData = false, isSaveResponseData = false)
    @PostMapping("/draft/save")
    @Operation(
            summary = "Saves a Skill draft",
            description = "Saves the draft only; does not change the current running version")
    public AjaxResult saveDraft(@Valid @RequestBody SkillPackageAdminRequests.DraftSaveRequest request) {
        return AjaxResult.success(
                skillPackageAdminService.saveDraft(request, SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query') and @ss.hasPermi('right-hand:skill:edit')")
    @PostMapping("/draft/validate")
    @Operation(summary = "Validates a Skill draft", description = "Read-only validation; does not save or publish")
    public AjaxResult validateDraft(@Valid @RequestBody SkillPackageAdminRequests.DraftValidateRequest request) {
        return AjaxResult.success(skillPackageAdminService.validateDraft(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query') and @ss.hasPermi('right-hand:skill:edit')")
    @Log(
            title = "Skill 草稿放弃",
            businessType = BusinessType.UPDATE,
            isSaveRequestData = false,
            isSaveResponseData = false)
    @PostMapping("/draft/discard")
    @Operation(
            summary = "Discards a Skill draft",
            description = "Releases the current active draft so drafting can restart from any historical version")
    public AjaxResult discardDraft(@Valid @RequestBody SkillPackageAdminRequests.DraftDiscardRequest request) {
        skillPackageAdminService.discard(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query') and @ss.hasPermi('right-hand:skill:edit')")
    @Log(
            title = "Skill 版本发布",
            businessType = BusinessType.INSERT,
            isSaveRequestData = false,
            isSaveResponseData = false)
    @PostMapping("/draft/publish")
    @Operation(
            summary = "Publishes an immutable Skill version",
            description =
                    "Does not switch the current version automatically after publishing, preventing accidental draft operations from affecting runtime")
    public AjaxResult publishDraft(@Valid @RequestBody SkillPackageAdminRequests.DraftPublishRequest request) {
        return AjaxResult.success(
                skillPackageAdminService.publish(request, SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:query') and @ss.hasPermi('right-hand:skill:edit')")
    @Log(title = "Skill 版本切换", businessType = BusinessType.UPDATE)
    @PostMapping("/version/activate")
    @Operation(summary = "Switches the current running Skill version")
    public AjaxResult activateVersion(@Valid @RequestBody SkillPackageAdminRequests.VersionActivateRequest request) {
        skillPackageAdminService.activate(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:run:list')")
    @PostMapping("/run/list")
    @Operation(summary = "Lists Skill Run audit summaries with pagination")
    public AjaxResult runs(@Valid @RequestBody(required = false) SkillAdminRequests.RunPageRequest request) {
        return page(skillAdminService.pageRuns(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:skill:run:query')")
    @PostMapping("/run/detail")
    @Operation(summary = "Queries Skill Run details")
    public AjaxResult runDetail(@Valid @RequestBody SkillAdminRequests.DetailRequest request) {
        return AjaxResult.success(skillAdminService.getRun(request.getId()));
    }

    private static AjaxResult page(SkillAdminVO.PageResult<?> page) {
        AjaxResult result = AjaxResult.success();
        result.put("total", page.getTotal());
        result.put("data", page.getData());
        return result;
    }
}
