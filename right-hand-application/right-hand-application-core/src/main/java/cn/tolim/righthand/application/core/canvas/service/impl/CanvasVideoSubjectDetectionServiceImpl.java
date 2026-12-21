package cn.tolim.righthand.application.core.canvas.service.impl;

import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasResource;
import cn.tolim.righthand.application.core.canvas.dto.CanvasRequests;
import cn.tolim.righthand.application.core.canvas.service.CanvasAccessService;
import cn.tolim.righthand.application.core.canvas.service.CanvasResourceService;
import cn.tolim.righthand.application.core.canvas.service.CanvasVideoSubjectDetectionService;
import cn.tolim.righthand.communal.image.DetectImageObjectsInput;
import cn.tolim.righthand.communal.image.DetectImageObjectsResult;
import cn.tolim.righthand.communal.image.ImageDetectionConfig;
import cn.tolim.righthand.communal.image.ImageDetectionConfigManager;
import cn.tolim.righthand.communal.image.ImageDetectionException;
import cn.tolim.righthand.communal.image.ImageDetectionSourceProbe;
import cn.tolim.righthand.communal.image.ImageObjectDetectionService;
import cn.tolim.righthand.communal.image.PixelBox;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CanvasVideoSubjectDetectionServiceImpl implements CanvasVideoSubjectDetectionService {
    private final CanvasAccessService accessService;
    private final CanvasResourceService resourceService;
    private final ImageDetectionConfigManager configManager;
    private final ImageDetectionSourceProbe sourceProbe;
    private final ImageObjectDetectionService detector;
    private final MediaUrlResolver mediaUrlResolver;
    private final ConfigService configService;

    @Override
    public Map<String, Object> detect(CanvasRequests.VideoSubjectDetect request, Long userId) {
        accessService.requireWorkspace(request.getWorkspaceId(), userId, "OWNER", "EDITOR");
        List<CanvasResource> resources = resourceService.requireResources(
                request.getWorkspaceId(), List.of(request.getFrameResourceId()), userId);
        CanvasResource frame = resources.get(0);
        if (!"IMAGE".equals(frame.getMediaType()) || !"ACTIVE".equals(frame.getStatus())) {
            throw new ServiceException(Messages.get(
                    "error.application_core.canvas.service.impl.canvas_video_subject_detection_service_impl.1"));
        }
        String traceId = UUID.randomUUID().toString();
        ImageDetectionConfig config = configManager.current();
        if (!config.enabled())
            throw new ServiceException(Messages.get(
                    "error.application_core.canvas.service.impl.canvas_video_subject_detection_service_impl.2"));
        DetectImageObjectsInput source;
        try {
            if ("COS_OBJECT".equals(config.cosImageAccessMode())) {
                source = sourceProbe.cosObject(cosKey(frame.getStorageUrl(), config), config, traceId);
            } else {
                source = sourceProbe.verifiedUrl(mediaUrlResolver.toFullUrl(frame.getStorageUrl()), traceId);
            }
            DetectImageObjectsResult result = detector.detect(source, "canvas-video:" + userId);
            List<Map<String, Object>> candidates = new ArrayList<>();
            int index = 0;
            for (var object : result.objects()) {
                PixelBox box = object.box();
                if (box == null || box.width() <= 0 || box.height() <= 0) continue;
                double x = clamp((double) box.x() / source.imageWidth());
                double y = clamp((double) box.y() / source.imageHeight());
                double width = Math.min((double) box.width() / source.imageWidth(), 1 - x);
                double height = Math.min((double) box.height() / source.imageHeight(), 1 - y);
                if (width <= 0 || height <= 0) continue;
                Map<String, Object> candidate = new LinkedHashMap<>();
                candidate.put("id", "object-" + ++index);
                candidate.put("label", Objects.toString(object.label(), "识别主体"));
                candidate.put("confidence", object.confidence());
                candidate.put("rect", Map.of("x", x, "y", y, "w", width, "h", height));
                candidate.put("thumbnailUrl", mediaUrlResolver.toFullUrl(frame.getStorageUrl()));
                candidates.add(candidate);
            }
            return Map.of("candidates", candidates, "frameResourceId", request.getFrameResourceId());
        } catch (ImageDetectionException error) {
            throw new ServiceException(error.getMessage());
        }
    }

    private String cosKey(String storageUrl, ImageDetectionConfig config) {
        if (storageUrl == null || storageUrl.isBlank())
            throw new ServiceException(Messages.get(
                    "error.application_core.canvas.service.impl.canvas_video_subject_detection_service_impl.3"));
        try {
            URI uri = URI.create(mediaUrlResolver.toFullUrl(storageUrl));
            if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    || uri.getQuery() != null
                    || uri.getUserInfo() != null
                    || uri.getPort() != -1) {
                throw new IllegalArgumentException();
            }
            Map<String, String> oss = configService.getConfigValues("oss");
            URI publicDomain = URI.create(oss.getOrDefault("resourceAccessDomain", ""));
            String cosHost = config.bucketName() + ".cos." + config.region() + ".myqcloud.com";
            if (!Objects.equals(uri.getHost(), publicDomain.getHost()) && !Objects.equals(uri.getHost(), cosHost))
                throw new IllegalArgumentException();
            String key = uri.getPath().replaceFirst("^/", "");
            if (key.isBlank() || key.contains("..") || key.contains("\\")) throw new IllegalArgumentException();
            return key;
        } catch (RuntimeException error) {
            throw new ServiceException(Messages.get(
                    "error.application_core.canvas.service.impl.canvas_video_subject_detection_service_impl.4"));
        }
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
