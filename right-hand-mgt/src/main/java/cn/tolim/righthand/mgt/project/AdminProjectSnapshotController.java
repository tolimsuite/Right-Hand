package cn.tolim.righthand.mgt.project;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.project.snapshot.dto.AdminProjectCopyLabelRequest;
import cn.tolim.righthand.application.core.project.snapshot.dto.AdminProjectSnapshotRebuildRequest;
import cn.tolim.righthand.application.core.project.snapshot.service.IProjectSnapshotService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/project-copy")
@RequiredArgsConstructor
@Tag(name = "Project copy management")
public class AdminProjectSnapshotController {
    private final IProjectSnapshotService projectSnapshotService;

    @PreAuthorize("@ss.hasPermi('right-hand:publish:edit')")
    @Log(title = "项目复制标签", businessType = BusinessType.UPDATE)
    @PostMapping("/label")
    @Operation(
            summary = "Modify tags of a copied project",
            description = "Can be set only on projects with a copy source; an empty value restores the default label")
    public AjaxResult updateLabel(@Valid @RequestBody AdminProjectCopyLabelRequest request) {
        projectSnapshotService.updateCopyLabel(request, SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.consumer.asset.controller.user_comic_asset_controller.2"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand:publish:edit')")
    @Log(title = "重建项目发布快照", businessType = BusinessType.UPDATE)
    @PostMapping("/snapshot/rebuild")
    @Operation(
            summary = "Rebuilds the publish snapshot",
            description =
                    "Generates a new revision only when the reviewed content of the published project has not changed; identical content is not regenerated")
    public AjaxResult rebuildSnapshot(@Valid @RequestBody AdminProjectSnapshotRebuildRequest request) {
        projectSnapshotService.rebuildApprovedSnapshot(request, SecurityUtils.getUsername());
        return AjaxResult.success(Messages.get("message.mgt.project.admin_project_snapshot_controller.1"));
    }
}
