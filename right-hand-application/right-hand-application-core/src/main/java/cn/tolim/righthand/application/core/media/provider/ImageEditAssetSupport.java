package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.media.dto.AuthorizedImageAssetSnapshot;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.util.MediaBytesFetcher;
import cn.tolim.righthand.communal.integration.image.ManagedImageIO;
import cn.tolim.righthand.communal.oss.factory.OssFactory;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.exif.ExifIFD0Directory;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ImageEditAssetSupport {
    private static final int MAX_RESULT_EDGE_FEATHER_PIXELS = 12;
    public static final int MAX_INPUT_BYTES = 50 * 1024 * 1024;
    private static final int REQUIRED_IMAGE_TIMEOUT_MS = 15_000;
    public static final long MAX_PIXELS = 20_000_000L;

    private ImageEditAssetSupport() {}

    public record BinaryImage(byte[] bytes, BufferedImage image) {}

    public record Dimensions(int width, int height) {}

    public record OpenAiExpandPayload(byte[] image, byte[] mask) {}

    public record PreparedProtection(
            MediaImageGenerateRequest request, BufferedImage source, BufferedImage mask, boolean alphaEncoding) {}

    public static boolean isInpainting(MediaImageGenerateRequest request) {
        return request != null && "image_inpainting".equalsIgnoreCase(request.getCapabilityCode());
    }

    public static boolean isOutpainting(MediaImageGenerateRequest request) {
        return request != null && "image_outpainting".equalsIgnoreCase(request.getCapabilityCode());
    }

    public static boolean requiresResultProtection(MediaImageGenerateRequest request) {
        return isInpainting(request) || isOutpainting(request);
    }

    public static BinaryImage read(String source, String label) {
        var scope = ImageInputExecutionScope.current();
        if (scope != null && scope.contains(source)) return scope.read(source, label);
        return readUncached(source, label);
    }

    static BinaryImage readUncached(String source, String label) {
        if (source == null || source.isBlank()) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.1"));
        }
        byte[] bytes = dataUri(source);
        if (bytes == null) {
            MediaBytesFetcher.Content content =
                    MediaBytesFetcher.fetch(source, MAX_INPUT_BYTES, REQUIRED_IMAGE_TIMEOUT_MS);
            if (content.isEmpty()) {
                content = MediaBytesFetcher.fetch(source, MAX_INPUT_BYTES, REQUIRED_IMAGE_TIMEOUT_MS);
            }
            if (content.isEmpty() || content.truncated()) {
                log.warn(Messages.get(
                        "log.application_core.media.provider.image_edit_asset_support.1", label, content.truncated()));
                throw assetReadFailure(label, content);
            }
            bytes = content.bytes();
        }
        try {
            validateEncodedDimensions(bytes, label);
            BufferedImage image = ManagedImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null) {
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.image_edit_asset_support.2"));
            }
            image = normalizeOrientation(bytes, image, label);
            validatePixels(image, label);
            return new BinaryImage(bytes, image);
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.image_edit_asset_support.2", label, ex.getMessage()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.3"));
        }
    }

    private static BinaryImage readReference(MediaImageGenerateRequest request) {
        return readAuthorizedOrLegacy(request.getAuthorizedReferenceImage(), request.getReferenceImageUrl(), "原图");
    }

    public static BinaryImage readRequestReference(MediaImageGenerateRequest request, String source, String label) {
        var scope = ImageInputExecutionScope.current();
        if (scope != null && scope.contains(source)) return scope.read(source, label);
        if (request != null
                && request.getAuthorizedReferenceImages() != null
                && request.getAuthorizedReferenceImages().containsKey(source))
            return readAuthorizedOrLegacy(request.getAuthorizedReferenceImages().get(source), source, label);
        if (request != null && source != null && source.equals(request.getReferenceImageUrl())) {
            return readAuthorizedOrLegacy(request.getAuthorizedReferenceImage(), source, label);
        }
        return read(source, label);
    }

    private static ServiceException assetReadFailure(String label, MediaBytesFetcher.Content content) {
        String message = label + "读取失败";
        org.slf4j.LoggerFactory.getLogger("media-image-input")
                .warn(
                        "image input read failed, taskId={}, httpStatus={}, failureKind={}, truncated={}",
                        ImageInputExecutionScope.current() == null
                                ? null
                                : ImageInputExecutionScope.current().taskId(),
                        content.httpStatus(),
                        content.failureKind(),
                        content.truncated());
        return new ServiceException(message)
                .setTaskErrorJson(cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot.write(
                        cn.tolim.righthand.application.core.common.error.TaskErrorResult.of(
                                content.truncated()
                                        ? cn.tolim.righthand.application.core.common.error.TaskErrorCode
                                                .USER_FILE_TOO_LARGE
                                        : cn.tolim.righthand.application.core.common.error.TaskErrorCode
                                                .USER_FILE_DOWNLOAD_FAILED,
                                message)));
    }

    private static BinaryImage readMask(MediaImageGenerateRequest request) {
        return readAuthorizedOrLegacy(request.getAuthorizedMaskImage(), request.getMaskImageUrl(), "蒙版");
    }

    public static BinaryImage readStoredReference(String locator) {
        var content = MediaBytesFetcher.fetchAuthorized(locator, MAX_INPUT_BYTES, REQUIRED_IMAGE_TIMEOUT_MS);
        if (content.isEmpty() || content.truncated()) throw assetReadFailure("参考图", content);
        return decodeBinary(content.bytes(), "参考图");
    }

    private static BinaryImage readAuthorizedOrLegacy(
            AuthorizedImageAssetSnapshot snapshot, String source, String label) {
        if (snapshot == null) return read(source, label);
        var scope = ImageInputExecutionScope.current();
        return scope == null ? readAuthorizedUncached(snapshot, label) : scope.readAuthorized(snapshot, label);
    }

    static BinaryImage readAuthorizedUncached(AuthorizedImageAssetSnapshot snapshot, String label) {
        snapshot.requireValid(snapshot.getLocator(), label);
        MediaBytesFetcher.Content content =
                MediaBytesFetcher.fetchAuthorized(snapshot.getLocator(), MAX_INPUT_BYTES, REQUIRED_IMAGE_TIMEOUT_MS);
        if (content.isEmpty() || content.truncated()) {
            throw assetReadFailure(label, content);
        }
        if (!Long.valueOf(content.bytes().length).equals(snapshot.getFileSize())) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.4"));
        }
        BinaryImage image = decodeBinary(content.bytes(), label);
        if (image.image().getWidth() != snapshot.getWidth() || image.image().getHeight() != snapshot.getHeight()) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.5"));
        }
        return image;
    }

    public static BinaryImage decodeBinary(byte[] bytes, String label) {
        try {
            validateEncodedDimensions(bytes, label);
            BufferedImage image = ManagedImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.image_edit_asset_support.2"));
            image = normalizeOrientation(bytes, image, label);
            validatePixels(image, label);
            return new BinaryImage(bytes, image);
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.3"));
        }
    }

    public static Dimensions dimensions(String source, String label) {
        BufferedImage image = read(source, label).image();
        return new Dimensions(image.getWidth(), image.getHeight());
    }

    public static Dimensions authorizedDimensions(MediaImageGenerateRequest request, boolean mask, String label) {
        AuthorizedImageAssetSnapshot snapshot =
                mask ? request.getAuthorizedMaskImage() : request.getAuthorizedReferenceImage();
        String locator = mask ? request.getMaskImageUrl() : request.getReferenceImageUrl();
        if (snapshot == null) {
            throw cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode
                    .MEDIA_INPUT_METADATA_REQUIRED
                    .reject(Messages.get("error.application_core.media.provider.image_edit_asset_support.26", label));
        }
        snapshot.requireValid(locator, label);
        if (snapshot.getFileSize() > MAX_INPUT_BYTES) {
            throw cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode.MEDIA_INPUTS_INVALID
                    .reject(Messages.get("error.application_core.media.provider.image_edit_asset_support.27", label));
        }
        if ((long) snapshot.getWidth() > MAX_PIXELS / snapshot.getHeight()) {
            throw cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode.MEDIA_INPUTS_INVALID
                    .reject(Messages.get("error.application_core.media.provider.image_edit_asset_support.28", label));
        }
        return new Dimensions(snapshot.getWidth(), snapshot.getHeight());
    }

    public static Dimensions validateAuthorizedEditMetadata(MediaImageGenerateRequest request) {
        Dimensions source = authorizedDimensions(request, false, "原图");
        if (request.getMaskImageUrl() != null && !request.getMaskImageUrl().isBlank()) {
            Dimensions mask = authorizedDimensions(request, true, "蒙版");
            if (source.width() != mask.width() || source.height() != mask.height()) {
                throw cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode.MEDIA_INPUTS_INVALID
                        .reject(Messages.get("error.application_core.media.provider.image_edit_asset_support.29"));
            }
        }
        return source;
    }

    public static Dimensions verifiedDimensions(MediaImageGenerateRequest request, String label) {
        BinaryImage image = readReference(request);
        return new Dimensions(image.image().getWidth(), image.image().getHeight());
    }

    public static BufferedImage verifiedSourceImage(MediaImageGenerateRequest request) {
        return readReference(request).image();
    }

    public static void verifyAuthorizedAssets(MediaImageGenerateRequest request) {
        if (request == null || request.getAuthorizedReferenceImage() == null) return;
        BinaryImage source = readReference(request);
        if (request.getAuthorizedMaskImage() != null) {
            BinaryImage mask = readMask(request);
            requireSameSize(source.image(), mask.image());
        }
    }

    public static byte[] toOpenAiMask(MediaImageGenerateRequest request) {
        BinaryImage source = readReference(request);
        return toOpenAiMask(request, source.image());
    }

    public static byte[] toOpenAiMask(MediaImageGenerateRequest request, BufferedImage source) {
        BinaryImage mask = readMask(request);
        requireSameSize(source, mask.image());
        BufferedImage output =
                new BufferedImage(mask.image().getWidth(), mask.image().getHeight(), BufferedImage.TYPE_INT_ARGB);
        boolean alphaEncoding = isAlpha(request.getMaskEncoding());
        validateAlphaEncoding(mask.image(), alphaEncoding);
        validateNonEmptySelection(mask.image(), alphaEncoding);
        for (int y = 0; y < output.getHeight(); y++) {
            for (int x = 0; x < output.getWidth(); x++) {
                int argb = mask.image().getRGB(x, y);
                int edit = editAmount(argb, alphaEncoding);
                int nativeAlpha = 255 - edit;
                output.setRGB(x, y, (nativeAlpha << 24) | 0x00ffffff);
            }
        }
        return png(output);
    }

    public static byte[] toOpenAiExpandInput(MediaImageGenerateRequest request) {
        return prepareOpenAiExpand(request).image();
    }

    public static byte[] toOpenAiExpandMask(MediaImageGenerateRequest request) {
        return prepareOpenAiExpand(request).mask();
    }

    public static OpenAiExpandPayload prepareOpenAiExpand(MediaImageGenerateRequest request) {
        BinaryImage source = readReference(request);
        validateExpand(request, source.image(), null);
        BufferedImage canvas =
                new BufferedImage(request.getTargetWidth(), request.getTargetHeight(), BufferedImage.TYPE_INT_ARGB);
        copyRows(source.image(), canvas, request.getSourceX(), request.getSourceY());
        BufferedImage mask =
                new BufferedImage(request.getTargetWidth(), request.getTargetHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = mask.createGraphics();
        try {
            graphics.setColor(new java.awt.Color(255, 255, 255, 255));
            graphics.fillRect(
                    request.getSourceX(),
                    request.getSourceY(),
                    source.image().getWidth(),
                    source.image().getHeight());
        } finally {
            graphics.dispose();
        }
        return new OpenAiExpandPayload(png(canvas), png(mask));
    }

    public static String toWanMaskUrl(MediaImageGenerateRequest request) {
        BinaryImage source = readReference(request);
        BinaryImage mask = readMask(request);
        requireSameSize(source.image(), mask.image());
        BufferedImage output =
                new BufferedImage(mask.image().getWidth(), mask.image().getHeight(), BufferedImage.TYPE_INT_RGB);
        boolean alphaEncoding = isAlpha(request.getMaskEncoding());
        validateAlphaEncoding(mask.image(), alphaEncoding);
        validateNonEmptySelection(mask.image(), alphaEncoding);
        for (int y = 0; y < output.getHeight(); y++) {
            for (int x = 0; x < output.getWidth(); x++) {
                int argb = mask.image().getRGB(x, y);
                int edit = editAmount(argb, alphaEncoding);
                output.setRGB(x, y, (edit << 16) | (edit << 8) | edit);
            }
        }
        try {
            return OssFactory.instance()
                    .uploadSuffix(png(output), ".png", "image/png")
                    .getUrl();
        } catch (Exception ex) {
            log.error(Messages.get("log.application_core.media.provider.image_edit_asset_support.3", ex.getMessage()));
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.6"));
        }
    }

    public static byte[] protectResult(MediaImageGenerateRequest request, byte[] generatedBytes) {
        if (!requiresResultProtection(request)) {
            return generatedBytes;
        }
        return protectResult(prepareResultProtection(request), generatedBytes);
    }

    public static PreparedProtection prepareResultProtection(MediaImageGenerateRequest request) {
        if (!requiresResultProtection(request)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.7"));
        }
        BinaryImage source = readReference(request);
        if (isOutpainting(request)) {
            validateExpand(request, source.image(), null);
            return new PreparedProtection(request, source.image(), null, false);
        }
        BinaryImage mask = readMask(request);
        requireSameSize(source.image(), mask.image());
        boolean alphaEncoding = isAlpha(request.getMaskEncoding());
        validateAlphaEncoding(mask.image(), alphaEncoding);
        validateNonEmptySelection(mask.image(), alphaEncoding);
        return new PreparedProtection(request, source.image(), mask.image(), alphaEncoding);
    }

    public static byte[] protectResult(PreparedProtection protection, byte[] generatedBytes) {
        if (protection == null)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.8"));
        MediaImageGenerateRequest request = protection.request();
        BufferedImage source = protection.source();
        BufferedImage generated = decode(generatedBytes, "生成结果");
        if (isOutpainting(request)) {
            generated = fitCanvas(generated, request.getTargetWidth(), request.getTargetHeight());
            validateExpand(request, source, generated);
            BufferedImage output =
                    new BufferedImage(generated.getWidth(), generated.getHeight(), BufferedImage.TYPE_INT_ARGB);
            copyRows(generated, output, 0, 0);
            copyRows(source, output, request.getSourceX(), request.getSourceY());
            return png(output);
        }
        BufferedImage mask = protection.mask();
        generated = fitCanvas(generated, source.getWidth(), source.getHeight());
        BufferedImage output =
                new BufferedImage(generated.getWidth(), generated.getHeight(), BufferedImage.TYPE_INT_ARGB);
        int featherRadius =
                Math.min(MAX_RESULT_EDGE_FEATHER_PIXELS, Math.min(source.getWidth(), source.getHeight()) / 16);
        byte[] innerDistance =
                featherRadius == 0 ? null : innerEditDistance(mask, protection.alphaEncoding(), featherRadius);
        for (int y = 0; y < output.getHeight(); y++) {
            for (int x = 0; x < output.getWidth(); x++) {
                int maskArgb = mask.getRGB(x, y);
                int edit = editAmount(maskArgb, protection.alphaEncoding());
                if (innerDistance != null && edit == 255) {
                    int distance = innerDistance[y * output.getWidth() + x] & 0xff;
                    if (distance <= featherRadius) {
                        edit = (255 * distance + featherRadius / 2) / (featherRadius + 1);
                    }
                }
                output.setRGB(x, y, blend(source.getRGB(x, y), generated.getRGB(x, y), edit));
            }
        }
        return png(output);
    }

    private static byte[] innerEditDistance(BufferedImage mask, boolean alphaEncoding, int radius) {
        int width = mask.getWidth();
        int height = mask.getHeight();
        byte[] distance = new byte[width * height];
        int full = radius + 1;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = y * width + x;
                if (editAmount(mask.getRGB(x, y), alphaEncoding) == 0) continue;
                int value = full;
                if (x > 0) value = Math.min(value, (distance[index - 1] & 0xff) + 1);
                if (y > 0) value = Math.min(value, (distance[index - width] & 0xff) + 1);
                distance[index] = (byte) value;
            }
        }
        for (int y = height - 1; y >= 0; y--) {
            for (int x = width - 1; x >= 0; x--) {
                int index = y * width + x;
                int value = distance[index] & 0xff;
                if (value == 0) continue;
                if (x + 1 < width) value = Math.min(value, (distance[index + 1] & 0xff) + 1);
                if (y + 1 < height) value = Math.min(value, (distance[index + width] & 0xff) + 1);
                distance[index] = (byte) value;
            }
        }
        return distance;
    }

    public static byte[] fitWholeImageResult(BufferedImage source, byte[] generatedBytes) {
        if (source == null)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.9"));
        BufferedImage generated = decode(generatedBytes, "生成结果");
        return png(fitCanvas(generated, source.getWidth(), source.getHeight()));
    }

    private static BufferedImage fitCanvas(BufferedImage generated, int width, int height) {
        if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.10"));
        }
        if (generated.getWidth() == width && generated.getHeight() == height) return generated;
        BufferedImage fitted = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = fitted.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(generated, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return fitted;
    }

    public static void validateExpand(MediaImageGenerateRequest request) {
        BinaryImage source = readReference(request);
        validateExpand(request, source.image(), null);
    }

    public static void validateExpand(MediaImageGenerateRequest request, Dimensions dimensions) {
        if (dimensions == null || dimensions.width() <= 0 || dimensions.height() <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.11"));
        }
        validateExpandGeometry(request, dimensions.width(), dimensions.height(), null);
    }

    private static void validateExpand(
            MediaImageGenerateRequest request, BufferedImage source, BufferedImage generated) {
        validateExpandGeometry(request, source.getWidth(), source.getHeight(), generated);
    }

    private static void validateExpandGeometry(
            MediaImageGenerateRequest request, int sourceWidth, int sourceHeight, BufferedImage generated) {
        Integer targetWidth = request.getTargetWidth();
        Integer targetHeight = request.getTargetHeight();
        Integer sourceX = request.getSourceX();
        Integer sourceY = request.getSourceY();
        if (targetWidth == null
                || targetHeight == null
                || sourceX == null
                || sourceY == null
                || targetWidth <= 0
                || targetHeight <= 0
                || sourceX < 0
                || sourceY < 0
                || (long) sourceX + sourceWidth > targetWidth
                || (long) sourceY + sourceHeight > targetHeight) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.12"));
        }
        if ((long) targetWidth * targetHeight > MAX_PIXELS) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.13"));
        }
        if (targetWidth == sourceWidth && targetHeight == sourceHeight && sourceX == 0 && sourceY == 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.14"));
        }
        if (generated != null && (generated.getWidth() != targetWidth || generated.getHeight() != targetHeight)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.15"));
        }
    }

    private static BufferedImage decode(byte[] bytes, String label) {
        try {
            validateEncodedDimensions(bytes, label);
            BufferedImage image = ManagedImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.image_edit_asset_support.2"));
            validatePixels(image, label);
            return image;
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.3"));
        }
    }

    private static void validatePixels(BufferedImage image, String label) {
        if ((long) image.getWidth() * image.getHeight() > MAX_PIXELS) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.16"));
        }
    }

    private static void validateEncodedDimensions(byte[] bytes, String label) throws Exception {
        try (ImageInputStream input = ManagedImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null)
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.image_edit_asset_support.2"));
            java.util.Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext())
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.image_edit_asset_support.2"));
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String format = reader.getFormatName();
                String normalizedFormat = format == null ? "" : format.trim().toLowerCase(Locale.ROOT);
                if (!java.util.Set.of("png", "jpeg", "jpg", "webp").contains(normalizedFormat)) {
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.image_edit_asset_support.17"));
                }
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS) {
                    throw new ServiceException(
                            Messages.get("error.application_core.media.provider.image_edit_asset_support.16"));
                }
            } finally {
                reader.dispose();
            }
        }
    }

    private static void validateAlphaEncoding(BufferedImage mask, boolean alphaEncoding) {
        if (!alphaEncoding) return;
        if (!mask.getColorModel().hasAlpha())
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.18"));
    }

    private static void validateNonEmptySelection(BufferedImage mask, boolean alphaEncoding) {
        boolean hasEditArea = false;
        for (int y = 0; y < mask.getHeight() && !hasEditArea; y++) {
            for (int x = 0; x < mask.getWidth(); x++) {
                int argb = mask.getRGB(x, y);
                if (editAmount(argb, alphaEncoding) == 255) {
                    hasEditArea = true;
                    break;
                }
            }
        }
        if (!hasEditArea)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.19"));
    }

    private static void requireSameSize(BufferedImage left, BufferedImage right) {
        if (left.getWidth() != right.getWidth() || left.getHeight() != right.getHeight()) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.20"));
        }
    }

    private static boolean isAlpha(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!"ALPHA".equals(normalized) && !"BLACK_WHITE".equals(normalized)) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.21"));
        }
        return "ALPHA".equals(normalized);
    }

    private static int luminance(int argb) {
        int red = (argb >>> 16) & 0xff;
        int green = (argb >>> 8) & 0xff;
        int blue = argb & 0xff;
        return (red * 299 + green * 587 + blue * 114 + 500) / 1000;
    }

    private static int binaryEdit(int argb) {
        return luminance(argb) >= 128 ? 255 : 0;
    }

    private static int editAmount(int argb, boolean alphaEncoding) {
        return alphaEncoding ? (((argb >>> 24) & 0xff) < 128 ? 255 : 0) : binaryEdit(argb);
    }

    private static void copyRows(BufferedImage source, BufferedImage target, int targetX, int targetY) {
        int[] row = new int[source.getWidth()];
        for (int y = 0; y < source.getHeight(); y++) {
            source.getRGB(0, y, source.getWidth(), 1, row, 0, source.getWidth());
            target.setRGB(targetX, targetY + y, source.getWidth(), 1, row, 0, source.getWidth());
        }
    }

    private static BufferedImage normalizeOrientation(byte[] bytes, BufferedImage source, String label) {
        int orientation = 1;
        try {
            var metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(bytes));
            ExifIFD0Directory directory = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            if (directory != null && directory.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
                orientation = directory.getInt(ExifIFD0Directory.TAG_ORIENTATION);
            }
        } catch (Exception ex) {
            log.debug(Messages.get(
                    "log.application_core.media.provider.image_edit_asset_support.4", label, ex.getMessage()));
        }
        if (orientation <= 1) return source;
        if (orientation > 8)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.22"));
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        boolean swap = orientation >= 5;
        BufferedImage output = new BufferedImage(
                swap ? sourceHeight : sourceWidth, swap ? sourceWidth : sourceHeight, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < sourceHeight; y++) {
            for (int x = 0; x < sourceWidth; x++) {
                int dx;
                int dy;
                switch (orientation) {
                    case 2 -> {
                        dx = sourceWidth - 1 - x;
                        dy = y;
                    }
                    case 3 -> {
                        dx = sourceWidth - 1 - x;
                        dy = sourceHeight - 1 - y;
                    }
                    case 4 -> {
                        dx = x;
                        dy = sourceHeight - 1 - y;
                    }
                    case 5 -> {
                        dx = y;
                        dy = x;
                    }
                    case 6 -> {
                        dx = sourceHeight - 1 - y;
                        dy = x;
                    }
                    case 7 -> {
                        dx = sourceHeight - 1 - y;
                        dy = sourceWidth - 1 - x;
                    }
                    case 8 -> {
                        dx = y;
                        dy = sourceWidth - 1 - x;
                    }
                    default -> {
                        dx = x;
                        dy = y;
                    }
                }
                output.setRGB(dx, dy, source.getRGB(x, y));
            }
        }
        return output;
    }

    private static int blend(int source, int generated, int edit) {
        int inverse = 255 - edit;
        int a = (((source >>> 24) & 0xff) * inverse + ((generated >>> 24) & 0xff) * edit + 127) / 255;
        int r = (((source >>> 16) & 0xff) * inverse + ((generated >>> 16) & 0xff) * edit + 127) / 255;
        int g = (((source >>> 8) & 0xff) * inverse + ((generated >>> 8) & 0xff) * edit + 127) / 255;
        int b = ((source & 0xff) * inverse + (generated & 0xff) * edit + 127) / 255;
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static byte[] png(BufferedImage image) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!ManagedImageIO.write(image, "png", output))
                throw new ServiceException(
                        Messages.get("error.application_core.media.provider.image_edit_asset_support.23"));
            return output.toByteArray();
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.23"));
        }
    }

    private static byte[] dataUri(String source) {
        if (source == null || !source.regionMatches(true, 0, "data:", 0, 5)) return null;
        int comma = source.indexOf(',');
        if (comma < 0 || !source.substring(0, comma).toLowerCase(Locale.ROOT).contains(";base64")) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.24"));
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(source.substring(comma + 1));
        } catch (IllegalArgumentException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.24"));
        }
        if (bytes.length == 0 || bytes.length > MAX_INPUT_BYTES)
            throw new ServiceException(
                    Messages.get("error.application_core.media.provider.image_edit_asset_support.25"));
        return bytes;
    }
}
