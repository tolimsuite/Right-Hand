package cn.tolim.righthand.application.core.canvas.service;

public interface CanvasRuntimeReservationService {
    Reservation reserve(
            Long runId,
            Long workspaceId,
            String objectId,
            Long expectedVersion,
            String editSessionId,
            String lockToken,
            Long userId);

    Reservation assertReserved(Long runId, Long userId);

    void renew(Long runId);

    void release(Long runId);

    record Reservation(Long projectId, Long workspaceId, String objectId, Long nodeVersion, Long userId) {}
}
