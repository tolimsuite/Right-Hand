package cn.tolim.righthand.application.core.canvas.service;

import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.Workspace;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import java.util.List;
import java.util.Map;

public interface CanvasAccessService {
    RightHandComicProject requireProject(Long projectId, Long userId);

    RightHandComicProject requireOwner(Long projectId, Long userId);

    String requireRole(Long projectId, Long userId, String... allowedRoles);

    Workspace requireWorkspace(Long workspaceId, Long userId, String... allowedRoles);

    Map<String, Object> config();

    Map<String, Object> effectiveEntitlements(Long userId, Long projectId);

    void requireFeature(Long userId, Long projectId, String entitlementCode);

    int entitlementLimit(Long userId, Long projectId, String entitlementCode, int fallback);

    List<Map<String, Object>> defaultEntitlements();

    void evictConfiguration();
}
