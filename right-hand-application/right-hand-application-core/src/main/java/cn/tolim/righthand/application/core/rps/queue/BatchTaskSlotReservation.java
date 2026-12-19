package cn.tolim.righthand.application.core.rps.queue;

import java.util.List;

public record BatchTaskSlotReservation(Long projectId, Long episodeId, List<String> logicalTypes, String ownerToken) {}
