package cn.tolim.righthand.application.core.canvas.service;

import cn.tolim.righthand.application.core.canvas.dto.CanvasRequests;
import java.util.Map;

public interface CanvasImageSplitService {
    Map<String, Object> split(CanvasRequests.ImageSplit request, Long userId);
}
