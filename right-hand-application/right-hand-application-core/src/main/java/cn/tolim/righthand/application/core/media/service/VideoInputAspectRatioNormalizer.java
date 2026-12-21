package cn.tolim.righthand.application.core.media.service;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.MediaInternalOptionKeys;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.communal.integration.image.ManagedImageIO;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.moderation.fetch.ImageBytesFetcher;
import cn.tolim.righthand.communal.moderation.fetch.ImageBytesFetcher.FetchOutcome;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class VideoInputAspectRatioNormalizer {

    private static final long MAX_IMAGE_PIXELS = 50_000_000L;

    private static final int MAX_IMAGE_BYTES = 50 * 1024 * 1024;

    private static final String TEMP_IMAGE_DIR = "media/video-input-aspect";

    private static final double ASPECT_RATIO_TOLERANCE = 0.005D;

    private static final Pattern RESOLUTION_PATTERN = Pattern.compile("(\\d{3,4})[pP]");

    private static final Set<String> SINGLE_IMAGE_KEYS = Set.of(
            "image",
            "imageurl",
            "image_url",
            "firstframeimageurl",
            "first_frame_url",
            "firstimageurl",
            "first_image_url",
            "first_image",
            "lastframeimageurl",
            "last_frame_url",
            "lastimageurl",
            "last_image_url",
            "last_image",
            "startimageurl",
            "start_image_url",
            "start_image",
            "keyimage",
            "key_image",
            "key_image_url",
            "endimageurl",
            "end_image_url",
            "end_image");

    private static final Set<String> IMAGE_LIST_KEYS = Set.of("images", "referenceimages", "image_urls", "key_images");

    private static final String FIT_CONTAIN = "CONTAIN";

    private static final String FIT_COVER = "COVER";

    private final ImageBytesFetcher imageBytesFetcher;
    private final OssTemplate ossTemplate;
    private final MediaUrlResolver mediaUrlResolver;

    public boolean normalize(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        if (Objects.isNull(request) || !ModelCapabilityResolver.isVideoAspectRatioFollowInput(modelConfig)) {
            return false;
        }
        String targetAspectRatio =
                ModelCapabilityResolver.resolveVideoAspectRatio(modelConfig, request.getAspectRatio());
        Map<String, Object> options = request.getOptions();
        if (options != null && options.containsKey(MediaInternalOptionKeys.NORMALIZED_VIDEO_INPUTS)) {
            return applyProviderAspectRatio(modelConfig, request);
        }
        if (!ModelCapabilityResolver.isConcreteAspectRatio(targetAspectRatio)) {
            return applyProviderAspectRatio(modelConfig, request);
        }
        if (options != null) {
            options = new LinkedHashMap<>(options);
            request.setOptions(options);
        }
        double targetRatio = parseAspectRatio(targetAspectRatio);
        int shortEdge = resolveShortEdge(options);
        String fitMode = resolveFitMode(modelConfig);
        Map<String, String> sourceToNormalized = new LinkedHashMap<>();
        Map<String, String> normalizedToSource = new LinkedHashMap<>();
        try {
            if (StrUtil.isNotBlank(request.getImageUrl())) {
                request.setImageUrl(normalizeUrl(
                        request.getImageUrl(),
                        targetRatio,
                        shortEdge,
                        fitMode,
                        sourceToNormalized,
                        normalizedToSource));
            }
            if (options != null) {
                normalizeMap(options, targetRatio, shortEdge, fitMode, sourceToNormalized, normalizedToSource);
            }
        } catch (RuntimeException ex) {
            deleteTemporaryObjects(normalizedToSource.keySet());
            throw ex;
        }
        boolean ratioChanged = applyProviderAspectRatio(modelConfig, request);
        if (normalizedToSource.isEmpty()) {
            return ratioChanged;
        }
        if (options == null) {
            options = new LinkedHashMap<>();
            request.setOptions(options);
        }
        options.put(MediaInternalOptionKeys.NORMALIZED_VIDEO_INPUTS, normalizedToSource);
        log.info(Messages.get(
                "log.application_core.media.service.video_input_aspect_ratio_normalizer.1",
                modelConfig == null ? null : modelConfig.getModelCode(),
                targetAspectRatio,
                fitMode,
                normalizedToSource.size()));
        return true;
    }

    private boolean applyProviderAspectRatio(AiModelConfigVo modelConfig, MediaVideoGenerateRequest request) {
        String providerAspectRatio = ModelCapabilityResolver.resolveVideoProviderAspectRatio(modelConfig);
        if (Objects.equals(request.getAspectRatio(), providerAspectRatio)) {
            return false;
        }
        request.setAspectRatio(providerAspectRatio);
        return true;
    }

    public boolean restoreAndCleanup(MediaVideoGenerateRequest request) {
        if (Objects.isNull(request) || request.getOptions() == null) {
            return false;
        }
        Object raw = request.getOptions().remove(MediaInternalOptionKeys.NORMALIZED_VIDEO_INPUTS);
        Map<String, String> normalizedToSource = toStringMap(raw);
        if (normalizedToSource.isEmpty()) {
            return false;
        }
        if (StrUtil.isNotBlank(request.getImageUrl())) {
            request.setImageUrl(normalizedToSource.getOrDefault(request.getImageUrl(), request.getImageUrl()));
        }
        restoreMap(request.getOptions(), normalizedToSource);
        deleteTemporaryObjects(normalizedToSource.keySet());
        return true;
    }

    @SuppressWarnings("unchecked")
    private void normalizeMap(
            Map<String, Object> map,
            double targetRatio,
            int shortEdge,
            String fitMode,
            Map<String, String> sourceToNormalized,
            Map<String, String> normalizedToSource) {
        for (Map.Entry<String, Object> entry : new ArrayList<>(map.entrySet())) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (MediaInternalOptionKeys.isInternal(key) && !MediaInternalOptionKeys.REFERENCE_IMAGES.equals(key)) {
                continue;
            }
            String normalizedKey = String.valueOf(key).toLowerCase(Locale.ROOT);
            if (value instanceof String url && SINGLE_IMAGE_KEYS.contains(normalizedKey)) {
                map.put(
                        key,
                        normalizeUrl(url, targetRatio, shortEdge, fitMode, sourceToNormalized, normalizedToSource));
            } else if (value instanceof List<?> rawList) {
                List<Object> list =
                        IMAGE_LIST_KEYS.contains(normalizedKey) ? new ArrayList<>(rawList) : (List<Object>) rawList;
                for (int i = 0; i < list.size(); i++) {
                    Object item = list.get(i);
                    if (item instanceof String url && IMAGE_LIST_KEYS.contains(normalizedKey)) {
                        list.set(
                                i,
                                normalizeUrl(
                                        url, targetRatio, shortEdge, fitMode, sourceToNormalized, normalizedToSource));
                    } else if (item instanceof Map<?, ?> nested) {
                        normalizeMap(
                                (Map<String, Object>) nested,
                                targetRatio,
                                shortEdge,
                                fitMode,
                                sourceToNormalized,
                                normalizedToSource);
                    }
                }
                if (IMAGE_LIST_KEYS.contains(normalizedKey)) {
                    map.put(key, list);
                }
            } else if (value instanceof Map<?, ?> nested) {
                normalizeMap(
                        (Map<String, Object>) nested,
                        targetRatio,
                        shortEdge,
                        fitMode,
                        sourceToNormalized,
                        normalizedToSource);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void restoreMap(Map<String, Object> map, Map<String, String> normalizedToSource) {
        for (Map.Entry<String, Object> entry : new ArrayList<>(map.entrySet())) {
            Object value = entry.getValue();
            if (value instanceof String text && normalizedToSource.containsKey(text)) {
                map.put(entry.getKey(), normalizedToSource.get(text));
            } else if (value instanceof List<?> rawList) {
                List<Object> list = (List<Object>) rawList;
                for (int i = 0; i < list.size(); i++) {
                    Object item = list.get(i);
                    if (item instanceof String text && normalizedToSource.containsKey(text)) {
                        list.set(i, normalizedToSource.get(text));
                    } else if (item instanceof Map<?, ?> nested) {
                        restoreMap((Map<String, Object>) nested, normalizedToSource);
                    }
                }
            } else if (value instanceof Map<?, ?> nested) {
                restoreMap((Map<String, Object>) nested, normalizedToSource);
            }
        }
    }

    private String normalizeUrl(
            String sourceUrl,
            double targetRatio,
            int shortEdge,
            String fitMode,
            Map<String, String> sourceToNormalized,
            Map<String, String> normalizedToSource) {
        if (StrUtil.isBlank(sourceUrl)) {
            return sourceUrl;
        }
        String cached = sourceToNormalized.get(sourceUrl);
        if (cached != null) {
            return cached;
        }
        try {
            byte[] sourceBytes = readImageBytes(sourceUrl);
            BufferedImage source = decodeImage(sourceBytes, sourceUrl);
            if (source == null) {
                log.error(Messages.get(
                        "log.application_core.media.service.video_input_aspect_ratio_normalizer.2", sourceUrl));
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.1"));
            }
            double sourceRatio = (double) source.getWidth() / source.getHeight();
            if (Math.abs(sourceRatio - targetRatio) <= ASPECT_RATIO_TOLERANCE) {
                sourceToNormalized.put(sourceUrl, sourceUrl);
                return sourceUrl;
            }
            int[] dimensions = resolveTargetDimensions(targetRatio, shortEdge);
            if (dimensions[0] <= 0 || dimensions[1] <= 0 || (long) dimensions[0] * dimensions[1] > MAX_IMAGE_PIXELS) {
                log.error(Messages.get(
                        "log.application_core.media.service.video_input_aspect_ratio_normalizer.3",
                        dimensions[0],
                        dimensions[1],
                        sourceUrl));
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.2"));
            }
            BufferedImage canvas = new BufferedImage(dimensions[0], dimensions[1], BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = canvas.createGraphics();
            try {
                graphics.setColor(Color.BLACK);
                graphics.fillRect(0, 0, dimensions[0], dimensions[1]);
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                double widthScale = (double) dimensions[0] / source.getWidth();
                double heightScale = (double) dimensions[1] / source.getHeight();
                double scale = FIT_COVER.equals(fitMode)
                        ? Math.max(widthScale, heightScale)
                        : Math.min(widthScale, heightScale);
                int drawWidth = Math.max(1, (int) Math.round(source.getWidth() * scale));
                int drawHeight = Math.max(1, (int) Math.round(source.getHeight() * scale));
                int x = (dimensions[0] - drawWidth) / 2;
                int y = (dimensions[1] - drawHeight) / 2;
                graphics.drawImage(source, x, y, drawWidth, drawHeight, null);
            } finally {
                graphics.dispose();
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!ManagedImageIO.write(canvas, "jpg", output)) {
                log.error(Messages.get(
                        "log.application_core.media.service.video_input_aspect_ratio_normalizer.4", sourceUrl));
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.1"));
            }
            String stored = ossTemplate.uploadBytes(output.toByteArray(), "video-input.jpg", TEMP_IMAGE_DIR);
            String providerUrl = mediaUrlResolver.toProviderUrl(mediaUrlResolver.toFullUrl(stored));
            sourceToNormalized.put(sourceUrl, providerUrl);
            normalizedToSource.put(providerUrl, sourceUrl);
            return providerUrl;
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error(
                    Messages.get("log.application_core.media.service.video_input_aspect_ratio_normalizer.5", sourceUrl),
                    ex);
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.1"));
        }
    }

    private byte[] readImageBytes(String url) {
        String sourceUrl =
                StrUtil.startWithAnyIgnoreCase(url, "http://", "https://") ? url : mediaUrlResolver.toFullUrl(url);
        FetchOutcome outcome = imageBytesFetcher.resolve(sourceUrl);
        if (!outcome.isUseUrl()) {
            return validateImageBytes(outcome.getBytes(), url);
        }
        try (HttpResponse response =
                HttpRequest.get(outcome.getUrl()).timeout(10_000).execute()) {
            if (response.getStatus() < 200 || response.getStatus() >= 300) {
                log.error(Messages.get(
                        "log.application_core.media.service.video_input_aspect_ratio_normalizer.6",
                        response.getStatus(),
                        outcome.getUrl()));
                throw new ServiceException(
                        Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.3"));
            }
            return validateImageBytes(response.bodyBytes(), outcome.getUrl());
        }
    }

    private BufferedImage decodeImage(byte[] bytes, String url) throws Exception {
        try (ImageInputStream input = ManagedImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) {
                return null;
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * height > MAX_IMAGE_PIXELS) {
                    log.error(Messages.get(
                            "log.application_core.media.service.video_input_aspect_ratio_normalizer.7",
                            width,
                            height,
                            url));
                    throw new ServiceException(
                            Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.1"));
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    private byte[] validateImageBytes(byte[] bytes, String url) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES) {
            log.error(Messages.get(
                    "log.application_core.media.service.video_input_aspect_ratio_normalizer.8",
                    bytes == null ? null : bytes.length,
                    url));
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.1"));
        }
        return bytes;
    }

    private double parseAspectRatio(String value) {
        String normalized = ModelCapabilityResolver.normalize(StrUtil.blankToDefault(value, ""));
        String[] parts = normalized.split(":");
        if (parts.length != 2) {
            log.info(Messages.get("log.application_core.media.service.video_input_aspect_ratio_normalizer.9", value));
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.2"));
        }
        try {
            double width = Double.parseDouble(parts[0]);
            double height = Double.parseDouble(parts[1]);
            if (width <= 0 || height <= 0 || !Double.isFinite(width) || !Double.isFinite(height)) {
                throw new NumberFormatException("non-positive ratio");
            }
            return width / height;
        } catch (NumberFormatException ex) {
            log.info(Messages.get("log.application_core.media.service.video_input_aspect_ratio_normalizer.9", value));
            throw new ServiceException(
                    Messages.get("error.application_core.media.service.video_input_aspect_ratio_normalizer.2"));
        }
    }

    private int resolveShortEdge(Map<String, Object> options) {
        if (options != null && options.get("resolution") != null) {
            Matcher matcher = RESOLUTION_PATTERN.matcher(
                    String.valueOf(options.get("resolution")).trim());
            if (matcher.matches()) {
                return Math.max(360, Math.min(Integer.parseInt(matcher.group(1)), 2160));
            }
        }
        return 720;
    }

    private String resolveFitMode(AiModelConfigVo modelConfig) {
        String configured = ModelCapabilityResolver.readText(
                ModelCapabilityResolver.parseCapability(modelConfig == null ? null : modelConfig.getCapabilityJson()),
                ModelCapabilityResolver.KEY_INPUT_ASPECT_RATIO_FIT);
        if (FIT_COVER.equalsIgnoreCase(configured)) {
            return FIT_COVER;
        }
        if (StrUtil.isNotBlank(configured) && !FIT_CONTAIN.equalsIgnoreCase(configured)) {
            log.warn(Messages.get(
                    "log.application_core.media.service.video_input_aspect_ratio_normalizer.10",
                    modelConfig == null ? null : modelConfig.getModelCode(),
                    configured));
        }
        return FIT_CONTAIN;
    }

    private void deleteTemporaryObjects(Iterable<String> normalizedUrls) {
        for (String normalizedUrl : normalizedUrls) {
            try {
                if (!ossTemplate.deleteByUrl(normalizedUrl)) {
                    log.warn(Messages.get(
                            "log.application_core.media.service.video_input_aspect_ratio_normalizer.11",
                            normalizedUrl));
                }
            } catch (Exception ex) {
                log.warn(Messages.get(
                        "log.application_core.media.service.video_input_aspect_ratio_normalizer.12",
                        normalizedUrl,
                        ex.getMessage()));
            }
        }
    }

    private int[] resolveTargetDimensions(double ratio, int shortEdge) {
        int width;
        int height;
        if (ratio >= 1D) {
            height = shortEdge;
            width = even((int) Math.round(shortEdge * ratio));
        } else {
            width = shortEdge;
            height = even((int) Math.round(shortEdge / ratio));
        }
        return new int[] {even(width), even(height)};
    }

    private int even(int value) {
        return value % 2 == 0 ? value : value + 1;
    }

    private Map<String, String> toStringMap(Object raw) {
        Map<String, String> result = new LinkedHashMap<>();
        if (!(raw instanceof Map<?, ?> map)) {
            return result;
        }
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                result.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
            }
        }
        return result;
    }
}
