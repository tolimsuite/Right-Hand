package cn.tolim.righthand.canvas.node;

import cn.tolim.righthand.domain.canvas.CanvasMediaKind;
import cn.tolim.righthand.domain.canvas.CanvasNodeCategory;
import cn.tolim.righthand.domain.canvas.CanvasNodeTypeDescriptor;

import java.util.List;

public final class CanvasNodeTypeCatalog {

    private static final List<CanvasNodeTypeDescriptor> NODE_TYPES = List.of(
            new CanvasNodeTypeDescriptor("text", "Text", CanvasNodeCategory.TEXT, null, true, true, 340, 240),
            new CanvasNodeTypeDescriptor("image", "Image", CanvasNodeCategory.MEDIA, CanvasMediaKind.IMAGE,
                    true, true, 720, 405),
            new CanvasNodeTypeDescriptor("drawing", "Drawing", CanvasNodeCategory.MEDIA, CanvasMediaKind.IMAGE,
                    true, true, 440, 300),
            new CanvasNodeTypeDescriptor("script", "Script", CanvasNodeCategory.TEXT, null, true, false, 920, 360),
            new CanvasNodeTypeDescriptor("skill", "Skill", CanvasNodeCategory.TEXT, null, true, true, 360, 220),
            new CanvasNodeTypeDescriptor("config", "Config", CanvasNodeCategory.STRUCTURE, null,
                    true, true, 480, 390),
            new CanvasNodeTypeDescriptor("video", "Video", CanvasNodeCategory.MEDIA, CanvasMediaKind.VIDEO,
                    true, true, 720, 405),
            new CanvasNodeTypeDescriptor("audio", "Audio", CanvasNodeCategory.MEDIA, CanvasMediaKind.AUDIO,
                    true, true, 340, 120),
            new CanvasNodeTypeDescriptor("frame", "Frame", CanvasNodeCategory.STRUCTURE, null,
                    true, false, 760, 520),
            new CanvasNodeTypeDescriptor("panorama", "Panorama", CanvasNodeCategory.MEDIA, CanvasMediaKind.IMAGE,
                    true, true, 520, 300),
            new CanvasNodeTypeDescriptor("colorgrade", "Color grade", CanvasNodeCategory.MEDIA,
                    CanvasMediaKind.IMAGE, true, true, 420, 360),
            new CanvasNodeTypeDescriptor("media_conversion", "Media conversion", CanvasNodeCategory.MEDIA, null,
                    true, true, 480, 460),
            new CanvasNodeTypeDescriptor("batch_table", "Batch table", CanvasNodeCategory.DATA, null,
                    true, true, 1280, 560));

    public List<CanvasNodeTypeDescriptor> nodeTypes() {
        return NODE_TYPES;
    }
}
