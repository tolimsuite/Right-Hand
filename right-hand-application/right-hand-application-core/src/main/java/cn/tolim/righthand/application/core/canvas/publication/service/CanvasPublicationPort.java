package cn.tolim.righthand.application.core.canvas.publication.service;

import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONObject;
import java.util.Map;

public interface CanvasPublicationPort {
    void requireOwner(Long projectId, Long userId);

    void requireReader(Long projectId, Long userId);

    default void requireEditor(Long projectId, Long userId) {
        requireOwner(projectId, userId);
    }

    default void requireCopyCapacity(Long userId, String snapshotJson) {
        throw new cn.tolim.righthand.support.exception.ServiceException(
                Messages.get("error.application_core.canvas.publication.service.canvas_publication_port.1"));
    }

    boolean projectExists(Long projectId);

    long revision(Long projectId);

    Capture capture(
            Long projectId,
            Long userId,
            long expectedRevision,
            Long videoResourceId,
            Long coverResourceId,
            String sceneDocumentJson);

    Long copy(String snapshotJson, Long userId, String projectName, String operationId);

    JSONObject preview(String snapshotJson);

    default JSONObject compare(String referenceSnapshot, String currentSnapshot, Long currentProjectId) {
        return JSONObject.of("available", false);
    }

    default JSONObject authorizeResource(Long resourceId, Long userId) {
        throw new cn.tolim.righthand.support.exception.ServiceException(
                Messages.get("error.application_core.canvas.publication.service.canvas_publication_port.2"));
    }

    Map<String, String> workspaceSceneReferences(Long projectId);

    void validateSceneDocument(Long projectId, Long userId, JSONObject document, Map<String, String> legacyGaps);

    void lockSceneEditor(Long projectId, Long userId);

    default void requireBundleEditor(Long workspaceId, Long userId) {
        throw new cn.tolim.righthand.support.exception.ServiceException(
                Messages.get("error.application_core.canvas.publication.service.canvas_publication_bundle_service.1"));
    }

    default JSONObject existingBundle(Long workspaceId, Long userId, String operationId, String hash) {
        return null;
    }

    default JSONObject registerBundle(
            Long workspaceId, Long userId, String operationId, String hash, JSONObject manifest) {
        throw new cn.tolim.righthand.support.exception.ServiceException(
                Messages.get("error.application_core.canvas.publication.service.canvas_publication_bundle_service.1"));
    }

    default com.alibaba.fastjson2.JSONArray readBundles(
            Long workspaceId, Long userId, java.util.List<Long> resourceIds) {
        throw new cn.tolim.righthand.support.exception.ServiceException(
                Messages.get("error.application_core.canvas.publication.service.canvas_publication_port.3"));
    }

    record Capture(long revision, String projectName, String snapshotJson, String videoUrl, String coverUrl) {}
}
