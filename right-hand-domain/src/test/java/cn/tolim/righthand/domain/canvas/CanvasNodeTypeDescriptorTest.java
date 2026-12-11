package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CanvasNodeTypeDescriptorTest {

    @Test
    void keepsAValidDescriptor() {
        CanvasNodeTypeDescriptor descriptor = new CanvasNodeTypeDescriptor("image", "Image",
                CanvasNodeCategory.MEDIA, CanvasMediaKind.IMAGE, true, true, 720, 405);

        assertEquals("image", descriptor.name());
        assertEquals("Image", descriptor.label());
        assertEquals(CanvasNodeCategory.MEDIA, descriptor.category());
        assertEquals(CanvasMediaKind.IMAGE, descriptor.mediaKind());
        assertTrue(descriptor.resizable());
        assertTrue(descriptor.connectable());
        assertEquals(720, descriptor.defaultWidth());
        assertEquals(405, descriptor.defaultHeight());
    }

    @Test
    void acceptsADescriptorWithoutAMediaKind() {
        CanvasNodeTypeDescriptor descriptor = new CanvasNodeTypeDescriptor("frame", "Frame",
                CanvasNodeCategory.STRUCTURE, null, true, false, 760, 520);

        assertNull(descriptor.mediaKind());
        assertFalse(descriptor.connectable());
    }

    @Test
    void rejectsNamesOutsideTheCanvasNodeTypePattern() {
        for (String name : new String[]{null, "", "Image", "1image", "media-conversion", "batch table"}) {
            assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                    () -> new CanvasNodeTypeDescriptor(name, "Label", CanvasNodeCategory.TEXT, null, true, true,
                            10, 10)).errorCode());
        }
    }

    @Test
    void rejectsAMissingLabelOrCategory() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasNodeTypeDescriptor("text", " ", CanvasNodeCategory.TEXT, null, true, true,
                        10, 10)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasNodeTypeDescriptor("text", "Text", null, null, true, true, 10, 10)).errorCode());
    }

    @Test
    void rejectsNonPositiveDefaultSizes() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasNodeTypeDescriptor("text", "Text", CanvasNodeCategory.TEXT, null, true, true,
                        0, 10)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasNodeTypeDescriptor("text", "Text", CanvasNodeCategory.TEXT, null, true, true,
                        10, -1)).errorCode());
    }

    @Test
    void lowercasesTheWireValuesOfTheEnumerations() {
        assertEquals("text", CanvasNodeCategory.TEXT.wireValue());
        assertEquals("media", CanvasNodeCategory.MEDIA.wireValue());
        assertEquals("structure", CanvasNodeCategory.STRUCTURE.wireValue());
        assertEquals("data", CanvasNodeCategory.DATA.wireValue());
        assertEquals("image", CanvasMediaKind.IMAGE.wireValue());
        assertEquals("video", CanvasMediaKind.VIDEO.wireValue());
        assertEquals("audio", CanvasMediaKind.AUDIO.wireValue());
    }
}
