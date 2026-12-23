package cn.tolim.righthand.application.core.canvas.service;

import cn.tolim.righthand.application.core.canvas.dto.CanvasAudioOperationRequest;
import java.util.Map;

public interface CanvasAudioOperationService {
    /** Runs a deterministic trim, speed change or instruction split for an authorized canvas audio node. */
    Map<String, Object> operate(CanvasAudioOperationRequest request, Long userId);
}
