package cn.tolim.righthand.application.core.canvas.service;

import cn.tolim.righthand.application.core.canvas.dto.CanvasSmartEditComposeRequests;
import java.util.Map;

public interface CanvasSmartEditComposeService {
    Map<String, Object> submit(CanvasSmartEditComposeRequests.Submit request, Long userId);

    Map<String, Object> list(Long projectId, Long userId);

    Map<String, Object> cancel(CanvasSmartEditComposeRequests.Cancel request, Long userId);
}
