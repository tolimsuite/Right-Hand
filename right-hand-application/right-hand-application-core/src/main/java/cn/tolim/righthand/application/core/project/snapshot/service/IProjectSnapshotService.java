package cn.tolim.righthand.application.core.project.snapshot.service;

import cn.tolim.righthand.application.core.project.snapshot.dto.AdminProjectCopyLabelRequest;
import cn.tolim.righthand.application.core.project.snapshot.dto.AdminProjectSnapshotRebuildRequest;
import cn.tolim.righthand.application.core.project.snapshot.dto.ProjectSnapshotCopyRequest;
import cn.tolim.righthand.application.core.project.snapshot.vo.ProjectSnapshotCopyResultVO;
import cn.tolim.righthand.application.core.project.snapshot.vo.ProjectSnapshotPreviewVO;

public interface IProjectSnapshotService {
    void captureApprovedSnapshot(Long projectId, Long ownerUserId, String operator);

    ProjectSnapshotPreviewVO preview(Long projectId);

    ProjectSnapshotCopyResultVO copy(ProjectSnapshotCopyRequest request, Long userId, String operator);

    void updateCopyLabel(AdminProjectCopyLabelRequest request, String operator);

    void rebuildApprovedSnapshot(AdminProjectSnapshotRebuildRequest request, String operator);
}
