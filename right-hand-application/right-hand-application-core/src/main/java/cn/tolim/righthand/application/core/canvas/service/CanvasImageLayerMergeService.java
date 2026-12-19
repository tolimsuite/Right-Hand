package cn.tolim.righthand.application.core.canvas.service;

import cn.tolim.righthand.application.core.canvas.dto.CanvasRequests;
import java.util.Map;

public interface CanvasImageLayerMergeService {
    Map<String, Object> merge(CanvasRequests.ImageLayerMerge request, Long userId);
}
