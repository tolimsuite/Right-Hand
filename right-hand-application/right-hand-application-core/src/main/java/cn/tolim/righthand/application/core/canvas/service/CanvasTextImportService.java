package cn.tolim.righthand.application.core.canvas.service;

import java.util.Map;
import org.springframework.web.multipart.MultipartFile;

public interface CanvasTextImportService {
    Map<String, Object> parse(Long workspaceId, MultipartFile file, Long userId);
}
