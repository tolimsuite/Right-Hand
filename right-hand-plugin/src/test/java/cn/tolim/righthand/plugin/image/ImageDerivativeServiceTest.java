package cn.tolim.righthand.plugin.image;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.domain.media.ImageDerivativeOperation;
import cn.tolim.righthand.domain.media.ImageFormat;
import cn.tolim.righthand.domain.media.WatermarkPosition;
import cn.tolim.righthand.plugin.PluginErrorCode;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageDerivativeServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id TASK_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final int RED = 0xFF0000;
    private static final int BLUE = 0x0000FF;
    private static final int BLACK = 0x000000;

    static {
        System.setProperty("java.awt.headless", "true");
    }

    private final Assets assets = new Assets();
    private final Storage storage = new Storage();
    private final ImageDerivativeService service = new ImageDerivativeService(assets, storage,
            Clock.fixed(NOW, ZoneOffset.UTC), 33_554_432L, 40_000_000L);

    @Test
    void cropsTheRequestedRegion() {
        BufferedImage source = twoToneBlock();
        MediaAsset sourceAsset = imageAsset(png(source), "image/png");

        MediaAsset derived = service.derive(sourceAsset.assetId(),
                List.of(new ImageDerivativeOperation.Crop(2, 0, 2, 2)));

        assertEquals(2, derived.width());
        assertEquals(2, derived.height());
        BufferedImage result = storedImage(derived);
        assertEquals(BLUE, result.getRGB(0, 0) & 0xFFFFFF);
        assertEquals(BLUE, result.getRGB(1, 1) & 0xFFFFFF);
    }

    @Test
    void rejectsACropOutsideTheSource() {
        MediaAsset sourceAsset = imageAsset(png(twoToneColumns()), "image/png");

        BizException exception = assertThrows(BizException.class, () -> service.derive(sourceAsset.assetId(),
                List.of(new ImageDerivativeOperation.Crop(1, 1, 2, 2))));

        assertEquals(PluginErrorCode.IMAGE_DERIVATIVE_INVALID_OPERATION, exception.errorCode());
    }

    @Test
    void resizesToTheRequestedDimensions() {
        MediaAsset sourceAsset = imageAsset(png(twoToneColumns()), "image/png");

        MediaAsset derived = service.derive(sourceAsset.assetId(),
                List.of(new ImageDerivativeOperation.Resize(8, 4)));

        assertEquals(8, derived.width());
        assertEquals(4, derived.height());
        BufferedImage result = storedImage(derived);
        assertEquals(8, result.getWidth());
        assertEquals(4, result.getHeight());
    }

    @Test
    void rotatesQuarterTurnsClockwise() {
        MediaAsset sourceAsset = imageAsset(png(twoToneColumns()), "image/png");

        BufferedImage clockwise = storedImage(service.derive(sourceAsset.assetId(),
                List.of(new ImageDerivativeOperation.Rotate(90))));
        assertEquals(1, clockwise.getWidth());
        assertEquals(2, clockwise.getHeight());
        assertEquals(RED, clockwise.getRGB(0, 0) & 0xFFFFFF);
        assertEquals(BLUE, clockwise.getRGB(0, 1) & 0xFFFFFF);

        BufferedImage halfTurn = storedImage(service.derive(sourceAsset.assetId(),
                List.of(new ImageDerivativeOperation.Rotate(180))));
        assertEquals(BLUE, halfTurn.getRGB(0, 0) & 0xFFFFFF);
        assertEquals(RED, halfTurn.getRGB(1, 0) & 0xFFFFFF);

        BufferedImage counterClockwise = storedImage(service.derive(sourceAsset.assetId(),
                List.of(new ImageDerivativeOperation.Rotate(270))));
        assertEquals(1, counterClockwise.getWidth());
        assertEquals(2, counterClockwise.getHeight());
        assertEquals(BLUE, counterClockwise.getRGB(0, 0) & 0xFFFFFF);
        assertEquals(RED, counterClockwise.getRGB(0, 1) & 0xFFFFFF);
    }

    @Test
    void rotateZeroKeepsTheSourceDimensions() {
        MediaAsset sourceAsset = imageAsset(png(twoToneColumns()), "image/png");

        MediaAsset derived = service.derive(sourceAsset.assetId(),
                List.of(new ImageDerivativeOperation.Rotate(0)));

        assertEquals(2, derived.width());
        assertEquals(1, derived.height());
    }

    @Test
    void reencodesToTheRequestedFormat() {
        MediaAsset sourceAsset = imageAsset(png(twoToneColumns()), "image/png");

        MediaAsset derived = service.derive(sourceAsset.assetId(),
                List.of(new ImageDerivativeOperation.Format(ImageFormat.JPEG)));

        assertEquals("image/jpeg", derived.mediaType());
        assertEquals(2, storedImage(derived).getWidth());
    }

    @Test
    void keepsTheSourceFormatWithoutAFormatOperation() {
        MediaAsset sourceAsset = imageAsset(jpeg(twoToneColumns()), "image/jpeg");

        MediaAsset derived = service.derive(sourceAsset.assetId(),
                List.of(new ImageDerivativeOperation.Crop(0, 0, 1, 1)));

        assertEquals("image/jpeg", derived.mediaType());
    }

    @Test
    void flattensTransparencyOverWhiteForJpegOutput() {
        MediaAsset sourceAsset = imageAsset(png(new BufferedImage(20, 10, BufferedImage.TYPE_INT_ARGB)),
                "image/png");

        MediaAsset derived = service.derive(sourceAsset.assetId(),
                List.of(new ImageDerivativeOperation.Format(ImageFormat.JPEG)));

        BufferedImage result = storedImage(derived);
        int rgb = result.getRGB(10, 5) & 0xFFFFFF;
        assertTrue(((rgb >> 16) & 0xFF) > 240, "expected white background but was " + Integer.toHexString(rgb));
    }

    @Test
    void drawsAnOpaqueWatermarkAtTheBottomRight() {
        MediaAsset sourceAsset = imageAsset(png(solid(120, 80, BLACK)), "image/png");

        MediaAsset derived = service.derive(sourceAsset.assetId(), List.of(new ImageDerivativeOperation.Watermark(
                "AIGC", WatermarkPosition.BOTTOM_RIGHT, 1.0, 4)));

        BufferedImage result = storedImage(derived);
        assertEquals(0, result.getRGB(0, 0) & 0xFFFFFF);
        assertTrue(brightPixels(result, 60, 40, 120, 80) > 0, "expected watermark pixels in the lower right");
        assertEquals(0, brightPixels(result, 0, 0, 60, 40));
    }

    @Test
    void placesTheWatermarkAtEveryPosition() {
        MediaAsset sourceAsset = imageAsset(png(solid(160, 120, BLACK)), "image/png");

        for (WatermarkPosition position : WatermarkPosition.values()) {
            MediaAsset derived = service.derive(sourceAsset.assetId(),
                    List.of(new ImageDerivativeOperation.Watermark("AIGC", position, 1.0, 4)));
            BufferedImage result = storedImage(derived);
            assertTrue(brightPixels(result, 0, 0, 160, 120) > 0, "expected watermark pixels for " + position);
        }
    }

    @Test
    void blendsASemiTransparentWatermark() {
        MediaAsset sourceAsset = imageAsset(png(solid(160, 120, BLACK)), "image/png");

        MediaAsset derived = service.derive(sourceAsset.assetId(), List.of(new ImageDerivativeOperation.Watermark(
                "AIGC", WatermarkPosition.CENTER, 0.5, 4)));

        BufferedImage result = storedImage(derived);
        assertTrue(blendedPixels(result) > 0, "expected semi-transparent watermark pixels");
    }

    @Test
    void appliesOperationsInOrder() {
        MediaAsset sourceAsset = imageAsset(png(solid(4, 4, RED)), "image/png");

        MediaAsset derived = service.derive(sourceAsset.assetId(), List.of(
                new ImageDerivativeOperation.Crop(0, 0, 2, 2),
                new ImageDerivativeOperation.Resize(1, 1),
                new ImageDerivativeOperation.Rotate(180)));

        assertEquals(1, derived.width());
        assertEquals(1, derived.height());
        assertEquals(RED, storedImage(derived).getRGB(0, 0) & 0xFFFFFF);
    }

    @Test
    void storesTheDerivedAssetWithSourceLinkage() {
        MediaAsset sourceAsset = imageAsset(png(twoToneColumns()), "image/png");

        MediaAsset derived = service.derive(sourceAsset.assetId(),
                List.of(new ImageDerivativeOperation.Crop(0, 0, 1, 1)));

        assertNotEquals(sourceAsset.assetId(), derived.assetId());
        assertEquals(TASK_ID, derived.taskId());
        assertEquals(CANVAS_ID, derived.canvasId());
        assertEquals("image/png", derived.mediaType());
        assertEquals(storage.contents.get(derived.uri()).length, derived.sizeBytes());
        assertTrue(derived.sha256().matches("^[a-f0-9]{64}$"));
        assertEquals(NOW, derived.createdAt());
        assertEquals(Optional.of(derived), assets.findById(derived.assetId()));
    }

    @Test
    void rejectsAnUnknownSourceAsset() {
        BizException exception = assertThrows(BizException.class,
                () -> service.derive(Id.generate(), List.of(new ImageDerivativeOperation.Rotate(90))));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
    }

    @Test
    void rejectsAnAssetWithoutStoredBytes() {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, "memory://assets/missing.png", "image/png",
                10L, 1, 1, null, null, NOW);
        assets.save(asset);

        BizException exception = assertThrows(BizException.class,
                () -> service.derive(asset.assetId(), List.of(new ImageDerivativeOperation.Rotate(90))));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
    }

    @Test
    void rejectsNonImageMediaTypes() {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, storage.store("video".getBytes()), "video/mp4",
                5L, null, null, 1000L, null, NOW);
        assets.save(asset);

        BizException exception = assertThrows(BizException.class,
                () -> service.derive(asset.assetId(), List.of(new ImageDerivativeOperation.Rotate(90))));

        assertEquals(PluginErrorCode.IMAGE_DERIVATIVE_MEDIA_UNSUPPORTED, exception.errorCode());
    }

    @Test
    void rejectsASourceAboveTheByteLimit() {
        ImageDerivativeService limited = new ImageDerivativeService(assets, storage, Clock.fixed(NOW, ZoneOffset.UTC),
                16L, 40_000_000L);
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, storage.store(png(twoToneColumns())),
                "image/png", 17L, null, null, null, null, NOW);
        assets.save(asset);

        BizException exception = assertThrows(BizException.class,
                () -> limited.derive(asset.assetId(), List.of(new ImageDerivativeOperation.Rotate(90))));

        assertEquals(PluginErrorCode.IMAGE_DERIVATIVE_SOURCE_TOO_LARGE, exception.errorCode());
    }

    @Test
    void rejectsStoredContentAboveTheByteLimit() {
        ImageDerivativeService limited = new ImageDerivativeService(assets, storage, Clock.fixed(NOW, ZoneOffset.UTC),
                16L, 40_000_000L);
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, storage.store(png(twoToneColumns())),
                "image/png", 4L, null, null, null, null, NOW);
        assets.save(asset);

        BizException exception = assertThrows(BizException.class,
                () -> limited.derive(asset.assetId(), List.of(new ImageDerivativeOperation.Rotate(90))));

        assertEquals(PluginErrorCode.IMAGE_DERIVATIVE_SOURCE_TOO_LARGE, exception.errorCode());
    }

    @Test
    void rejectsASourceAboveThePixelLimit() {
        ImageDerivativeService limited = new ImageDerivativeService(assets, storage, Clock.fixed(NOW, ZoneOffset.UTC),
                1_000_000L, 100L);
        MediaAsset asset = imageAsset(png(solid(20, 20, RED)), "image/png");

        BizException exception = assertThrows(BizException.class,
                () -> limited.derive(asset.assetId(), List.of(new ImageDerivativeOperation.Rotate(90))));

        assertEquals(PluginErrorCode.IMAGE_DERIVATIVE_SOURCE_TOO_LARGE, exception.errorCode());
    }

    @Test
    void rejectsUndecodableContent() {
        MediaAsset asset = imageAsset("not an image".getBytes(), "image/png");

        BizException exception = assertThrows(BizException.class,
                () -> service.derive(asset.assetId(), List.of(new ImageDerivativeOperation.Rotate(90))));

        assertEquals(PluginErrorCode.IMAGE_DERIVATIVE_DECODE_FAILED, exception.errorCode());
    }

    @Test
    void rejectsATruncatedImage() {
        MediaAsset asset = imageAsset(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0},
                "image/png");

        BizException exception = assertThrows(BizException.class,
                () -> service.derive(asset.assetId(), List.of(new ImageDerivativeOperation.Rotate(90))));

        assertEquals(PluginErrorCode.IMAGE_DERIVATIVE_DECODE_FAILED, exception.errorCode());
    }

    @Test
    void rejectsDerivativesWiderThanTheDimensionLimit() {
        MediaAsset asset = imageAsset(png(solid(9000, 1, RED)), "image/png");

        BizException exception = assertThrows(BizException.class,
                () -> service.derive(asset.assetId(), List.of(new ImageDerivativeOperation.Rotate(90))));

        assertEquals(PluginErrorCode.IMAGE_DERIVATIVE_INVALID_OPERATION, exception.errorCode());
    }

    @Test
    void rejectsAnEmptyOperationList() {
        MediaAsset asset = imageAsset(png(twoToneColumns()), "image/png");

        BizException exception = assertThrows(BizException.class,
                () -> service.derive(asset.assetId(), List.of()));

        assertEquals(PluginErrorCode.IMAGE_DERIVATIVE_INVALID_OPERATION, exception.errorCode());
    }

    @Test
    void rejectsMoreOperationsThanTheLimit() {
        MediaAsset asset = imageAsset(png(twoToneColumns()), "image/png");
        List<ImageDerivativeOperation> operations = IntStream.range(0, 17)
                .mapToObj(index -> (ImageDerivativeOperation) new ImageDerivativeOperation.Rotate(0))
                .toList();

        BizException exception = assertThrows(BizException.class,
                () -> service.derive(asset.assetId(), operations));

        assertEquals(PluginErrorCode.IMAGE_DERIVATIVE_INVALID_OPERATION, exception.errorCode());
    }

    @Test
    void rejectsMoreThanOneFormatOperation() {
        MediaAsset asset = imageAsset(png(twoToneColumns()), "image/png");

        BizException exception = assertThrows(BizException.class, () -> service.derive(asset.assetId(), List.of(
                new ImageDerivativeOperation.Format(ImageFormat.PNG),
                new ImageDerivativeOperation.Format(ImageFormat.JPEG))));

        assertEquals(PluginErrorCode.IMAGE_DERIVATIVE_INVALID_OPERATION, exception.errorCode());
    }

    private MediaAsset imageAsset(byte[] content, String mediaType) {
        MediaAsset asset = new MediaAsset(Id.generate(), TASK_ID, CANVAS_ID, storage.store(content), mediaType,
                content.length, null, null, null, null, NOW);
        assets.save(asset);
        return asset;
    }

    private BufferedImage storedImage(MediaAsset derived) {
        try {
            return ImageIO.read(new ByteArrayInputStream(storage.contents.get(derived.uri())));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static BufferedImage twoToneColumns() {
        BufferedImage image = new BufferedImage(2, 1, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, RED);
        image.setRGB(1, 0, BLUE);
        return image;
    }

    private static BufferedImage twoToneBlock() {
        BufferedImage image = new BufferedImage(4, 2, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                image.setRGB(x, y, x < 2 ? RED : BLUE);
            }
        }
        return image;
    }

    private static BufferedImage solid(int width, int height, int rgb) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(new Color(rgb));
            graphics.fillRect(0, 0, width, height);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static byte[] png(BufferedImage image) {
        return encode(image, "png");
    }

    private static byte[] jpeg(BufferedImage image) {
        return encode(image, "jpg");
    }

    private static byte[] encode(BufferedImage image, String format) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            assertTrue(ImageIO.write(image, format, buffer), "failed to encode test image");
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return buffer.toByteArray();
    }

    private static long brightPixels(BufferedImage image, int minX, int minY, int maxX, int maxY) {
        long count = 0;
        for (int y = minY; y < maxY; y++) {
            for (int x = minX; x < maxX; x++) {
                int red = (image.getRGB(x, y) >> 16) & 0xFF;
                if (red > 240) {
                    count++;
                }
            }
        }
        return count;
    }

    private static long blendedPixels(BufferedImage image) {
        long count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int red = (image.getRGB(x, y) >> 16) & 0xFF;
                if (red > 80 && red < 200) {
                    count++;
                }
            }
        }
        return count;
    }

    private static final class Assets implements AssetRepository {

        private final Map<Id, MediaAsset> assets = new LinkedHashMap<>();

        @Override
        public void save(MediaAsset asset) {
            assets.put(asset.assetId(), asset);
        }

        @Override
        public Optional<MediaAsset> findById(Id assetId) {
            return Optional.ofNullable(assets.get(assetId));
        }

        @Override
        public List<MediaAsset> findByTask(Id taskId) {
            return assets.values().stream().filter(asset -> taskId.equals(asset.taskId())).toList();
        }

        @Override
        public List<MediaAsset> findByCanvas(Id canvasId) {
            return assets.values().stream().filter(asset -> canvasId.equals(asset.canvasId())).toList();
        }

        @Override
        public void softDelete(Id assetId, Instant at) {
            assets.remove(assetId);
        }

        @Override
        public List<MediaAsset> findDeletedBefore(Instant cutoff, int limit) {
            return List.of();
        }

        @Override
        public void purge(Id assetId) {
            assets.remove(assetId);
        }
    }

    private static final class Storage implements ObjectStorage {

        private final Map<String, byte[]> contents = new HashMap<>();

        private String store(byte[] content) {
            String uri = "memory://assets/" + UUID.randomUUID();
            contents.put(uri, content);
            return uri;
        }

        @Override
        public String put(byte[] content, String mediaType) {
            return store(content);
        }

        @Override
        public Optional<byte[]> get(String uri) {
            return Optional.ofNullable(contents.get(uri));
        }

        @Override
        public Optional<byte[]> getRange(String uri, long offset, int length) {
            byte[] content = contents.get(uri);
            if (content == null || offset >= content.length) {
                return Optional.empty();
            }
            int end = (int) Math.min(content.length, offset + length);
            return Optional.of(Arrays.copyOfRange(content, (int) offset, end));
        }

        @Override
        public boolean delete(String uri) {
            return contents.remove(uri) != null;
        }

        @Override
        public Optional<String> presign(String uri, Duration ttl) {
            return Optional.empty();
        }
    }
}
