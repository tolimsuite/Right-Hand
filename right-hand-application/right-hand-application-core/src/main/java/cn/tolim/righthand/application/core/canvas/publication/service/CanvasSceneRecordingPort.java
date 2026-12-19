package cn.tolim.righthand.application.core.canvas.publication.service;

import java.util.List;

public interface CanvasSceneRecordingPort {
    int MAX_RECORDED_WAYPOINTS = 18000;

    void requireAppliedTakes(Long projectId, Long workspaceId, List<Reference> references);

    record Reference(String sceneKey, String clipId, String cameraId, Long takeId) {}
}
