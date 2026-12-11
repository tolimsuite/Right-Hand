package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ImageFormatTest {

    @Test
    void exposesTheWireValuesAndMediaTypes() {
        assertEquals(List.of("png", "jpeg"),
                List.of(ImageFormat.PNG.wireValue(), ImageFormat.JPEG.wireValue()));
        assertEquals("image/png", ImageFormat.PNG.mediaType());
        assertEquals("image/jpeg", ImageFormat.JPEG.mediaType());
    }

    @Test
    void resolvesEachWireValue() {
        for (ImageFormat format : ImageFormat.values()) {
            assertEquals(format, ImageFormat.fromWire(format.wireValue()));
        }
    }

    @Test
    void rejectsAnUnknownWireValue() {
        BizException exception = assertThrows(BizException.class, () -> ImageFormat.fromWire("webp"));

        assertEquals(CommunalErrorCode.INVALID_ENUM_CODE, exception.errorCode());
        assertEquals(List.of("webp"), exception.arguments());
    }
}
