package cn.tolim.righthand.communal.image;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.i18n.Messages;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class DefaultImageObjectDetectionService implements ImageObjectDetectionService {
    private static final int MIN_WIDTH = 32, MIN_HEIGHT = 32, MAX_WIDTH = 7680, MAX_HEIGHT = 4320;
    private static final long MAX_BYTES = 10L * 1024 * 1024;
    private final ImageDetectionConfigManager configManager;
    private final List<ImageObjectDetector> detectors;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public DefaultImageObjectDetectionService(
            ImageDetectionConfigManager configManager, List<ImageObjectDetector> detectors) {
        this.configManager = configManager;
        this.detectors = detectors;
    }

    @Override
    public DetectImageObjectsResult detect(DetectImageObjectsInput input, String callerKey) {
        ImageDetectionConfig config = configManager.current();
        if (!config.enabled())
            throw error(
                    ImageDetectionException.Code.DISABLED,
                    Messages.get("message.communal.image.default_image_object_detection_service.1"));
        validate(input, config);
        if (StrUtil.isBlank(callerKey))
            throw error(
                    ImageDetectionException.Code.INVALID_IMAGE,
                    Messages.get("message.communal.image.default_image_object_detection_service.2"));
        long minute = System.currentTimeMillis() / 60_000;
        AtomicBoolean allowed = new AtomicBoolean();
        windows.compute(callerKey, (key, old) -> {
            Window next = old == null || old.minute != minute ? new Window(minute) : old;
            if (next.calls < config.maxCallsPerUserMinute()) {
                next.calls++;
                allowed.set(true);
            }
            return next;
        });
        if (!allowed.get())
            throw error(
                    ImageDetectionException.Code.RATE_LIMITED,
                    Messages.get("message.communal.image.default_image_object_detection_service.3"));
        if (windows.size() > 10000) windows.entrySet().removeIf(e -> e.getValue().minute < minute - 1);
        ImageObjectDetector detector = detectors.stream()
                .filter(d -> Objects.equals(d.provider(), config.provider()))
                .findFirst()
                .orElseThrow(() -> error(
                        ImageDetectionException.Code.UNCONFIGURED,
                        Messages.get("message.communal.image.default_image_object_detection_service.4")));
        long start = System.nanoTime();
        try {
            DetectImageObjectsResult result = detector.detect(input, config);
            log.info(Messages.get(
                    "log.communal.image.default_image_object_detection_service.1",
                    result.provider(),
                    result.objects().size(),
                    (System.nanoTime() - start) / 1_000_000,
                    result.providerRequestId(),
                    input.requestTraceId()));
            return result;
        } catch (ImageDetectionException e) {
            log.warn(Messages.get(
                    "log.communal.image.default_image_object_detection_service.2",
                    e.getCode(),
                    e.getProviderCalls(),
                    (System.nanoTime() - start) / 1_000_000,
                    input.requestTraceId()));
            throw e;
        }
    }

    private void validate(DetectImageObjectsInput input, ImageDetectionConfig config) {
        if (input == null
                || input.source() == null
                || input.imageWidth() < MIN_WIDTH
                || input.imageHeight() < MIN_HEIGHT
                || input.imageWidth() > MAX_WIDTH
                || input.imageHeight() > MAX_HEIGHT
                || input.imageBytes() <= 0
                || input.imageBytes() > MAX_BYTES
                || !("png".equalsIgnoreCase(input.imageFormat())
                        || "jpg".equalsIgnoreCase(input.imageFormat())
                        || "jpeg".equalsIgnoreCase(input.imageFormat()))) {
            throw error(
                    ImageDetectionException.Code.INVALID_IMAGE,
                    Messages.get("message.communal.image.default_image_object_detection_service.5"));
        }
        ImageSource source = input.source();
        if (source.kind() == ImageSource.Kind.COS_OBJECT
                && (!config.bucketName().equals(source.bucket())
                        || !config.region().equals(source.region()))) {
            throw error(
                    ImageDetectionException.Code.INVALID_IMAGE,
                    Messages.get("message.communal.image.default_image_object_detection_service.6"));
        }
        if (source.kind() == ImageSource.Kind.VERIFIED_URL || "PUBLIC_URL".equals(config.cosImageAccessMode())) {
            try {
                URI uri = URI.create(source.url());
                if (!"https".equalsIgnoreCase(uri.getScheme())
                        || StrUtil.isBlank(uri.getHost())
                        || uri.getUserInfo() != null
                        || uri.getFragment() != null
                        || uri.getPort() != -1) {
                    throw new IllegalArgumentException();
                }
            } catch (RuntimeException e) {
                throw error(
                        ImageDetectionException.Code.INVALID_IMAGE,
                        Messages.get("message.communal.image.default_image_object_detection_service.7"));
            }
        }
    }

    private ImageDetectionException error(ImageDetectionException.Code code, String message) {
        return new ImageDetectionException(code, message, 0);
    }

    private static final class Window {
        private final long minute;
        private int calls;

        private Window(long minute) {
            this.minute = minute;
        }
    }
}
