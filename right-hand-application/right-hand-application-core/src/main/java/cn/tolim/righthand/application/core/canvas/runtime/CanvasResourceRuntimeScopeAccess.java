package cn.tolim.righthand.application.core.canvas.runtime;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.scope.ResolvedContextRef;
import cn.tolim.righthand.application.core.assistant.scope.RuntimeScopeAccess;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasResource;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.Workspace;
import cn.tolim.righthand.application.core.canvas.service.CanvasAccessService;
import cn.tolim.righthand.application.core.canvas.service.CanvasResourceService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONObject;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CanvasResourceRuntimeScopeAccess implements RuntimeScopeAccess {
    private final CanvasAccessService accessService;
    private final CanvasResourceService resourceService;

    @Override
    public boolean supports(String kind) {
        return "CANVAS_RESOURCE".equals(kind);
    }

    @Override
    public ResolvedContextRef resolvePinned(Long userId, AssistantRequests.ContextRef requested) {
        Resolved resolved = requireResource(userId, requested);
        if (StrUtil.isNotBlank(requested.getContentHash())
                && !Objects.equals(requested.getContentHash(), resolved.contentHash())) {
            stale("CANVAS_RESOURCE_CHANGED");
        }
        return contextRef(resolved);
    }

    @Override
    public ResolvedContextRef resolveCurrent(Long userId, AssistantRequests.ContextRef identity) {
        if (identity != null
                && (StrUtil.isNotBlank(identity.getContentHash()) || StrUtil.isNotBlank(identity.getVersion()))) {
            stale("CANVAS_RESOURCE_REFRESH_IDENTITY_INVALID");
        }
        return contextRef(requireResource(userId, identity));
    }

    private Resolved requireResource(Long userId, AssistantRequests.ContextRef requested) {
        if (userId == null
                || requested == null
                || !supports(requested.getKind())
                || requested.getWorkspaceId() == null
                || requested.getWorkspaceId() < 1
                || requested.getResourceId() == null
                || requested.getResourceId() < 1) {
            stale("CANVAS_RESOURCE_SCOPE_INVALID");
        }
        Workspace workspace;
        try {
            workspace = accessService.requireWorkspace(requested.getWorkspaceId(), userId, "OWNER", "EDITOR", "VIEWER");
        } catch (ServiceException denied) {
            throw new AssistantServiceException(
                    HttpStatus.FORBIDDEN.value(),
                    "ASSISTANT_SCOPE_DENIED",
                    Messages.get("error.application_core.canvas.runtime.canvas_resource_runtime_scope_access.1"),
                    "CANVAS_RESOURCE_DENIED");
        }
        CanvasResource resource;
        try {
            List<CanvasResource> rows =
                    resourceService.requireResources(workspace.getId(), List.of(requested.getResourceId()), userId);
            resource = rows.get(0);
        } catch (RuntimeException unavailable) {
            stale("CANVAS_RESOURCE_UNAVAILABLE");
            return null;
        }
        if (requested.getProjectId() != null && !Objects.equals(requested.getProjectId(), workspace.getProjectId())) {
            stale("CANVAS_RESOURCE_PROJECT_CHANGED");
        }
        if (!Objects.equals(resource.getProjectId(), workspace.getProjectId())
                || !Objects.equals(resource.getWorkspaceId(), workspace.getId())
                || !"ACTIVE".equals(resource.getStatus())
                || StrUtil.isBlank(resource.getStorageUrl())
                || StrUtil.isBlank(resource.getMediaType())) {
            stale("CANVAS_RESOURCE_UNAVAILABLE");
        }
        return new Resolved(workspace, resource, identityHash(resource));
    }

    public static String identityHash(CanvasResource resource) {
        if (resource == null) return null;
        JSONObject identity = new JSONObject();
        identity.put("resourceId", String.valueOf(resource.getId()));
        identity.put("projectId", String.valueOf(resource.getProjectId()));
        identity.put("workspaceId", String.valueOf(resource.getWorkspaceId()));
        identity.put("mediaType", resource.getMediaType());
        identity.put("storageUrl", resource.getStorageUrl());
        identity.put("fileSize", resource.getFileSize());
        identity.put("mimeType", resource.getMimeType());
        identity.put("metadata", resource.getMetadataJson());
        return SecureUtil.sha256(identity.toJSONString());
    }

    private ResolvedContextRef contextRef(Resolved resolved) {
        AssistantRequests.ContextRef ref = new AssistantRequests.ContextRef();
        ref.setKind("CANVAS_RESOURCE");
        ref.setProjectId(resolved.workspace().getProjectId());
        ref.setWorkspaceId(resolved.workspace().getId());
        ref.setResourceId(resolved.resource().getId());
        ref.setContentHash(resolved.contentHash());
        return new ResolvedContextRef(
                ref,
                "canvas:resource:" + resolved.workspace().getId() + ":"
                        + resolved.resource().getId() + ":" + resolved.contentHash(),
                "READ");
    }

    private static void stale(String reason) {
        throw new AssistantServiceException(
                HttpStatus.CONFLICT.value(),
                "ASSISTANT_CONTEXT_STALE",
                Messages.get("error.application_core.canvas.runtime.canvas_resource_runtime_scope_access.2"),
                reason);
    }

    private record Resolved(Workspace workspace, CanvasResource resource, String contentHash) {}
}
