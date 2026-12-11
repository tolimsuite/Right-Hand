package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ImageDerivativeOperationTest {

    private static final String TEXT = "AI generated";

    @Test
    void cropKeepsItsBounds() {
        ImageDerivativeOperation.Crop crop = new ImageDerivativeOperation.Crop(10, 20, 300, 400);

        assertEquals(10, crop.x());
        assertEquals(20, crop.y());
        assertEquals(300, crop.width());
        assertEquals(400, crop.height());
    }

    @Test
    void cropRejectsNegativeOriginsAndEmptyDimensions() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Crop(-1, 0, 10, 10)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Crop(0, -1, 10, 10)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Crop(0, 0, 0, 10)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Crop(0, 0, 10, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Crop(0, 0, 8193, 10)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Crop(0, 0, 10, 8193)).errorCode());
    }

    @Test
    void resizeBoundsBothEdges() {
        ImageDerivativeOperation.Resize resize = new ImageDerivativeOperation.Resize(640, 480);

        assertEquals(640, resize.width());
        assertEquals(480, resize.height());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Resize(0, 480)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Resize(640, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Resize(8193, 480)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Resize(640, 8193)).errorCode());
    }

    @Test
    void rotateAcceptsQuarterTurnsOnly() {
        for (int degrees : List.of(0, 90, 180, 270)) {
            assertEquals(degrees, new ImageDerivativeOperation.Rotate(degrees).degrees());
        }
        for (int degrees : List.of(-90, 45, 90 + 45, 360)) {
            assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                    () -> new ImageDerivativeOperation.Rotate(degrees)).errorCode());
        }
    }

    @Test
    void formatRequiresAKnownFormat() {
        assertEquals(ImageFormat.JPEG, new ImageDerivativeOperation.Format(ImageFormat.JPEG).format());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Format(null)).errorCode());
    }

    @Test
    void watermarkKeepsItsValueObject() {
        ImageDerivativeOperation.Watermark watermark = new ImageDerivativeOperation.Watermark(TEXT,
                WatermarkPosition.BOTTOM_RIGHT, 0.5, 16);

        assertEquals(TEXT, watermark.text());
        assertEquals(WatermarkPosition.BOTTOM_RIGHT, watermark.position());
        assertEquals(0.5, watermark.opacity());
        assertEquals(16, watermark.margin());
    }

    @Test
    void watermarkAcceptsTheOpacityAndMarginEdges() {
        assertEquals(0.0, new ImageDerivativeOperation.Watermark(TEXT, WatermarkPosition.CENTER, 0.0, 0).opacity());
        assertEquals(1.0, new ImageDerivativeOperation.Watermark(TEXT, WatermarkPosition.CENTER, 1.0, 4096)
                .opacity());
    }

    @Test
    void watermarkRejectsBlankOrOverlongText() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Watermark(" ", WatermarkPosition.CENTER, 0.5, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Watermark(null, WatermarkPosition.CENTER, 0.5, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Watermark("t".repeat(201), WatermarkPosition.CENTER, 0.5, 0))
                .errorCode());
    }

    @Test
    void watermarkRejectsMissingPositionAndOutOfRangeOpacity() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Watermark(TEXT, null, 0.5, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Watermark(TEXT, WatermarkPosition.CENTER, -0.1, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Watermark(TEXT, WatermarkPosition.CENTER, 1.1, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Watermark(TEXT, WatermarkPosition.CENTER, Double.NaN, 0))
                .errorCode());
    }

    @Test
    void watermarkRejectsAnOutOfRangeMargin() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Watermark(TEXT, WatermarkPosition.CENTER, 0.5, -1)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new ImageDerivativeOperation.Watermark(TEXT, WatermarkPosition.CENTER, 0.5, 4097)).errorCode());
    }
}
