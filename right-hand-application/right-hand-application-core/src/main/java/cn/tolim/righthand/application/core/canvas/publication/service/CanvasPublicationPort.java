package cn.tolim.righthand.application.core.canvas.publication.service;

import com.alibaba.fastjson2.JSONObject;
import java.util.Map;

public interface CanvasPublicationPort {
    void requireOwner(Long projectId, Long userId);

    void requireReader(Long projectId, Long userId);

    default void requireEditor(Long projectId, Long userId) {
        requireOwner(projectId, userId);
    }

    default void requireCopyCapacity(Long userId, String snapshotJson) {
        throw new cn.tolim.righthand.support.exception.ServiceException("当前环境尚未启用复制容量检查");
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
        throw new cn.tolim.righthand.support.exception.ServiceException("复制资源读取暂不可用");
    }

    Map<String, String> workspaceSceneReferences(Long projectId);

    void validateSceneDocument(Long projectId, Long userId, JSONObject document, Map<String, String> legacyGaps);

    void lockSceneEditor(Long projectId, Long userId);

    default void requireBundleEditor(Long workspaceId, Long userId) {
        throw new cn.tolim.righthand.support.exception.ServiceException("模型资源登记未启用");
    }

    default JSONObject existingBundle(Long workspaceId, Long userId, String operationId, String hash) {
        return null;
    }

    default JSONObject registerBundle(
            Long workspaceId, Long userId, String operationId, String hash, JSONObject manifest) {
        throw new cn.tolim.righthand.support.exception.ServiceException("模型资源登记未启用");
    }

    default com.alibaba.fastjson2.JSONArray readBundles(
            Long workspaceId, Long userId, java.util.List<Long> resourceIds) {
        throw new cn.tolim.righthand.support.exception.ServiceException("模型资源读取未启用");
    }

    record Capture(long revision, String projectName, String snapshotJson, String videoUrl, String coverUrl) {}
}
