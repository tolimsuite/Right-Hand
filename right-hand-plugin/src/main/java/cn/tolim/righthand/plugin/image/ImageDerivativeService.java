package cn.tolim.righthand.plugin.image;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.domain.media.ImageDerivativeOperation;
import cn.tolim.righthand.domain.media.ImageFormat;
import cn.tolim.righthand.plugin.PluginErrorCode;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;

public final class ImageDerivativeService {

    private static final String SHA256 = "SHA-256";
    private static final int MIN_FONT_SIZE = 12;
    private static final int MAX_FONT_SIZE = 192;
    private static final int FONT_SIZE_DIVISOR = 16;

    private final AssetRepository assetRepository;
    private final ObjectStorage objectStorage;
    private final Clock clock;
    private final long maxSourceBytes;
    private final long maxSourcePixels;

    public ImageDerivativeService(AssetRepository assetRepository, ObjectStorage objectStorage, Clock clock,
                                  long maxSourceBytes, long maxSourcePixels) {
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
        this.objectStorage = Validate.notNull(objectStorage, "objectStorage");
        this.clock = Validate.notNull(clock, "clock");
        this.maxSourceBytes = Validate.range(maxSourceBytes, "maxSourceBytes", 1, Long.MAX_VALUE);
        this.maxSourcePixels = Validate.range(maxSourcePixels, "maxSourcePixels", 1, Long.MAX_VALUE);
    }

    public MediaAsset derive(Id sourceAssetId, List<ImageDerivativeOperation> operations) {
        Validate.notNull(sourceAssetId, "sourceAssetId");
        Validate.notNull(operations, "operations");
        Validate.isTrue(!operations.isEmpty()
                        && operations.size() <= ImageDerivativeOperation.MAX_OPERATIONS,
                PluginErrorCode.IMAGE_DERIVATIVE_INVALID_OPERATION, operations.size());
        ImageFormat requestedFormat = requestedFormat(operations);
        MediaAsset source = assetRepository.findById(sourceAssetId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, sourceAssetId.value()));
        ImageFormat sourceFormat = sourceFormat(source);
        Validate.isTrue(source.sizeBytes() <= maxSourceBytes,
                PluginErrorCode.IMAGE_DERIVATIVE_SOURCE_TOO_LARGE, source.sizeBytes());
        byte[] content = objectStorage.get(source.uri())
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, sourceAssetId.value()));
        Validate.isTrue(content.length <= maxSourceBytes,
                PluginErrorCode.IMAGE_DERIVATIVE_SOURCE_TOO_LARGE, content.length);
        BufferedImage image = decode(content);
        for (ImageDerivativeOperation operation : operations) {
            image = apply(image, operation);
        }
        requireEncodableSize(image);
        ImageFormat outputFormat = requestedFormat == null ? sourceFormat : requestedFormat;
        byte[] encoded = encode(image, outputFormat);
        MediaAsset derived = new MediaAsset(Id.generate(), source.taskId(), source.canvasId(),
                objectStorage.put(encoded, outputFormat.mediaType()), outputFormat.mediaType(), encoded.length,
                image.getWidth(), image.getHeight(), source.durationMillis(), sha256(encoded), clock.instant());
        assetRepository.save(derived);
        return derived;
    }

    private static ImageFormat requestedFormat(List<ImageDerivativeOperation> operations) {
        ImageFormat format = null;
        for (ImageDerivativeOperation operation : operations) {
            if (operation instanceof ImageDerivativeOperation.Format formatting) {
                Validate.isTrue(format == null, PluginErrorCode.IMAGE_DERIVATIVE_INVALID_OPERATION, "format");
                format = formatting.format();
            }
        }
        return format;
    }

    private static ImageFormat sourceFormat(MediaAsset source) {
        return switch (source.mediaType()) {
            case "image/png" -> ImageFormat.PNG;
            case "image/jpeg" -> ImageFormat.JPEG;
            default -> throw new BizException(PluginErrorCode.IMAGE_DERIVATIVE_MEDIA_UNSUPPORTED,
                    source.mediaType());
        };
    }

    private BufferedImage decode(byte[] content) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Validate.isTrue(input != null, PluginErrorCode.IMAGE_DERIVATIVE_DECODE_FAILED, "stream");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            Validate.isTrue(readers.hasNext(), PluginErrorCode.IMAGE_DERIVATIVE_DECODE_FAILED, "reader");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                Validate.isTrue(pixels <= maxSourcePixels,
                        PluginErrorCode.IMAGE_DERIVATIVE_SOURCE_TOO_LARGE, pixels);
                BufferedImage image = reader.read(0);
                Validate.isTrue(image != null, PluginErrorCode.IMAGE_DERIVATIVE_DECODE_FAILED, "image");
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.IMAGE_DERIVATIVE_DECODE_FAILED, exception);
        }
    }

    private static BufferedImage apply(BufferedImage image, ImageDerivativeOperation operation) {
        return switch (operation) {
            case ImageDerivativeOperation.Crop crop -> crop(image, crop);
            case ImageDerivativeOperation.Resize resize -> resize(image, resize);
            case ImageDerivativeOperation.Rotate rotate -> rotate(image, rotate);
            case ImageDerivativeOperation.Format ignored -> image;
            case ImageDerivativeOperation.Watermark watermark -> watermark(image, watermark);
        };
    }

    private static BufferedImage crop(BufferedImage image, ImageDerivativeOperation.Crop crop) {
        Validate.isTrue(crop.x() + (long) crop.width() <= image.getWidth()
                        && crop.y() + (long) crop.height() <= image.getHeight(),
                PluginErrorCode.IMAGE_DERIVATIVE_INVALID_OPERATION, "crop");
        BufferedImage cropped = drawable(crop.width(), crop.height(), image.getColorModel().hasAlpha());
        Graphics2D graphics = cropped.createGraphics();
        try {
            graphics.drawImage(image, -crop.x(), -crop.y(), null);
        } finally {
            graphics.dispose();
        }
        return cropped;
    }

    private static BufferedImage resize(BufferedImage image, ImageDerivativeOperation.Resize resize) {
        BufferedImage resized = drawable(resize.width(), resize.height(), image.getColorModel().hasAlpha());
        Graphics2D graphics = resized.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(image, 0, 0, resize.width(), resize.height(), null);
        } finally {
            graphics.dispose();
        }
        return resized;
    }

    private static BufferedImage rotate(BufferedImage image, ImageDerivativeOperation.Rotate rotate) {
        int degrees = rotate.degrees();
        if (degrees == 0) {
            return image;
        }
        boolean quarterTurn = degrees == 90 || degrees == 270;
        int width = quarterTurn ? image.getHeight() : image.getWidth();
        int height = quarterTurn ? image.getWidth() : image.getHeight();
        BufferedImage rotated = drawable(width, height, image.getColorModel().hasAlpha());
        Graphics2D graphics = rotated.createGraphics();
        try {
            switch (degrees) {
                case 90 -> {
                    graphics.translate(width, 0);
                    graphics.rotate(Math.PI / 2);
                }
                case 180 -> {
                    graphics.translate(width, height);
                    graphics.rotate(Math.PI);
                }
                default -> {
                    graphics.translate(0, height);
                    graphics.rotate(3 * Math.PI / 2);
                }
            }
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return rotated;
    }

    private static BufferedImage watermark(BufferedImage image, ImageDerivativeOperation.Watermark watermark) {
        BufferedImage marked = copyOf(image);
        Graphics2D graphics = marked.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int fontSize = Math.clamp(Math.min(image.getWidth(), image.getHeight()) / FONT_SIZE_DIVISOR,
                    MIN_FONT_SIZE, MAX_FONT_SIZE);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, fontSize));
            FontMetrics metrics = graphics.getFontMetrics();
            int textWidth = metrics.stringWidth(watermark.text());
            int x = switch (watermark.position()) {
                case TOP_LEFT, BOTTOM_LEFT -> watermark.margin();
                case TOP_RIGHT, BOTTOM_RIGHT -> image.getWidth() - watermark.margin() - textWidth;
                case CENTER -> (image.getWidth() - textWidth) / 2;
            };
            int y = switch (watermark.position()) {
                case TOP_LEFT, TOP_RIGHT -> watermark.margin() + metrics.getAscent();
                case BOTTOM_LEFT, BOTTOM_RIGHT -> image.getHeight() - watermark.margin() - metrics.getDescent();
                case CENTER -> (image.getHeight() + metrics.getAscent() - metrics.getDescent()) / 2;
            };
            graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) watermark.opacity()));
            graphics.setColor(Color.WHITE);
            graphics.drawString(watermark.text(),
                    Math.clamp(x, 0, Math.max(0, image.getWidth() - textWidth)),
                    Math.clamp(y, metrics.getAscent(), Math.max(metrics.getAscent(),
                            image.getHeight() - metrics.getDescent())));
        } finally {
            graphics.dispose();
        }
        return marked;
    }

    private static void requireEncodableSize(BufferedImage image) {
        Validate.isTrue(image.getWidth() <= ImageDerivativeOperation.MAX_DIMENSION
                        && image.getHeight() <= ImageDerivativeOperation.MAX_DIMENSION,
                PluginErrorCode.IMAGE_DERIVATIVE_INVALID_OPERATION,
                image.getWidth() + "x" + image.getHeight());
    }

    private static byte[] encode(BufferedImage image, ImageFormat format) {
        BufferedImage encodable = format == ImageFormat.JPEG && image.getColorModel().hasAlpha()
                ? flatten(image)
                : image;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            Validate.isTrue(ImageIO.write(encodable, format.wireValue(), buffer),
                    PluginErrorCode.IMAGE_DERIVATIVE_ENCODE_FAILED, format.wireValue());
            return buffer.toByteArray();
        } catch (IOException exception) {
            throw new BizException(PluginErrorCode.IMAGE_DERIVATIVE_ENCODE_FAILED, exception, format.wireValue());
        }
    }

    private static BufferedImage flatten(BufferedImage image) {
        BufferedImage flattened = new BufferedImage(image.getWidth(), image.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = flattened.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return flattened;
    }

    private static BufferedImage copyOf(BufferedImage image) {
        BufferedImage copy = drawable(image.getWidth(), image.getHeight(), image.getColorModel().hasAlpha());
        Graphics2D graphics = copy.createGraphics();
        try {
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return copy;
    }

    private static BufferedImage drawable(int width, int height, boolean alpha) {
        return new BufferedImage(width, height, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(SHA256).digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }
}
