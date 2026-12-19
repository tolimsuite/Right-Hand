package cn.tolim.righthand.application.core.canvas.service;

import cn.tolim.righthand.application.core.canvas.dto.CanvasRequests;
import java.util.Map;

public interface CanvasVideoSubjectDetectionService {
    Map<String, Object> detect(CanvasRequests.VideoSubjectDetect request, Long userId);
}
