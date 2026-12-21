package cn.tolim.righthand.consumer.project.snapshot;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.project.snapshot.dto.ProjectSnapshotPreviewRequest;
import cn.tolim.righthand.application.core.project.snapshot.service.IProjectSnapshotService;
import cn.tolim.righthand.communal.annotation.Anonymous;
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
@RequestMapping(API_PATH + "/public/project")
@RequiredArgsConstructor
@Tag(
        name = "Project publishing workflow",
        description = "Reads an immutable workflow snapshot that has been approved and made public by its author")
public class PublicProjectSnapshotController {
    private final IProjectSnapshotService projectSnapshotService;

    @Anonymous
    @PostMapping("/preview")
    @Operation(
            summary = "Preview the project publishing flow",
            description =
                    "Returns readable nodes and connections from the currently approved version; subsequent author edits to the draft do not change this response")
    public AjaxResult preview(@Valid @RequestBody ProjectSnapshotPreviewRequest request) {
        return AjaxResult.success(projectSnapshotService.preview(request.getId()));
    }
}
