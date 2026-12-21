package cn.tolim.righthand.consumer.project.snapshot;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.project.snapshot.dto.ProjectSnapshotCopyRequest;
import cn.tolim.righthand.application.core.project.snapshot.service.IProjectSnapshotService;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/user/project")
@RequiredArgsConstructor
@Tag(name = "Project publishing workflow", description = "从审核通过的电影流程快照创建独立工程")
public class UserProjectSnapshotController {
    private final IProjectSnapshotService projectSnapshotService;

    @PostMapping("/copy")
    @Operation(
            summary = "Copies a film project",
            description =
                    "Copies only the workflow and preview timeline, not the final video; requestId is used for safe retries and deduplication")
    public AjaxResult copy(@Valid @RequestBody ProjectSnapshotCopyRequest request) {
        return AjaxResult.success(
                Messages.get("message.consumer.project.snapshot.user_project_snapshot_controller.1"),
                projectSnapshotService.copy(request, SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }
}
