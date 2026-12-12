package cn.tolim.righthand.canvas.node;

import cn.tolim.righthand.domain.canvas.CanvasMediaKind;
import cn.tolim.righthand.domain.canvas.CanvasNodeCategory;
import cn.tolim.righthand.domain.canvas.CanvasNodeTypeDescriptor;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CanvasNodeTypeCatalogTest {

    private final CanvasNodeTypeCatalog catalog = new CanvasNodeTypeCatalog();

    @Test
    void listsTheThirteenBuiltinNodeTypesInACanonicalOrder() {
        assertEquals(List.of("text", "image", "drawing", "script", "skill", "config", "video", "audio",
                        "frame", "panorama", "colorgrade", "media_conversion", "batch_table"),
                catalog.nodeTypes().stream().map(CanvasNodeTypeDescriptor::name).toList());
    }

    @Test
    void carriesTheDefaultSizesOfTheReferenceCanvas() {
        assertEquals(720, descriptor("image").defaultWidth());
        assertEquals(405, descriptor("image").defaultHeight());
        assertEquals(920, descriptor("script").defaultWidth());
        assertEquals(360, descriptor("script").defaultHeight());
        assertEquals(1280, descriptor("batch_table").defaultWidth());
        assertEquals(560, descriptor("batch_table").defaultHeight());
        assertEquals(340, descriptor("audio").defaultWidth());
        assertEquals(120, descriptor("audio").defaultHeight());
    }

    @Test
    void assignsCategoriesPerNodeFamily() {
        Map<String, CanvasNodeCategory> categories = new LinkedHashMap<>();
        for (CanvasNodeTypeDescriptor descriptor : catalog.nodeTypes()) {
            categories.put(descriptor.name(), descriptor.category());
        }

        assertEquals(CanvasNodeCategory.TEXT, categories.get("text"));
        assertEquals(CanvasNodeCategory.TEXT, categories.get("script"));
        assertEquals(CanvasNodeCategory.TEXT, categories.get("skill"));
        assertEquals(CanvasNodeCategory.MEDIA, categories.get("image"));
        assertEquals(CanvasNodeCategory.MEDIA, categories.get("colorgrade"));
        assertEquals(CanvasNodeCategory.MEDIA, categories.get("media_conversion"));
        assertEquals(CanvasNodeCategory.STRUCTURE, categories.get("config"));
        assertEquals(CanvasNodeCategory.STRUCTURE, categories.get("frame"));
        assertEquals(CanvasNodeCategory.DATA, categories.get("batch_table"));
    }

    @Test
    void assignsMediaKindsOnlyWhereMediaIsConsumedOrProduced() {
        Map<String, CanvasMediaKind> mediaKinds = new LinkedHashMap<>();
        for (CanvasNodeTypeDescriptor descriptor : catalog.nodeTypes()) {
            if (descriptor.mediaKind() != null) {
                mediaKinds.put(descriptor.name(), descriptor.mediaKind());
            }
        }

        assertEquals(Map.of("image", CanvasMediaKind.IMAGE, "drawing", CanvasMediaKind.IMAGE,
                        "video", CanvasMediaKind.VIDEO, "audio", CanvasMediaKind.AUDIO,
                        "panorama", CanvasMediaKind.IMAGE, "colorgrade", CanvasMediaKind.IMAGE),
                mediaKinds);
        assertNull(descriptor("media_conversion").mediaKind());
        assertNull(descriptor("text").mediaKind());
    }

    @Test
    void marksScriptAndFrameAsNotConnectable() {
        assertFalse(descriptor("script").connectable());
        assertFalse(descriptor("frame").connectable());
        for (CanvasNodeTypeDescriptor descriptor : catalog.nodeTypes()) {
            if (!"script".equals(descriptor.name()) && !"frame".equals(descriptor.name())) {
                assertTrue(descriptor.connectable(), descriptor.name());
            }
            assertTrue(descriptor.resizable(), descriptor.name());
        }
    }

    @Test
    void exposesAnImmutableCatalogOfUniqueNames() {
        List<CanvasNodeTypeDescriptor> nodeTypes = catalog.nodeTypes();

        assertEquals(nodeTypes.size(), nodeTypes.stream().map(CanvasNodeTypeDescriptor::name).distinct().count());
        assertThrows(UnsupportedOperationException.class, () -> nodeTypes.add(descriptor("text")));
    }

    private CanvasNodeTypeDescriptor descriptor(String name) {
        return catalog.nodeTypes().stream()
                .filter(descriptor -> descriptor.name().equals(name))
                .findFirst()
                .orElseThrow();
    }
}
