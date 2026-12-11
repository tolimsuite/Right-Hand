package cn.tolim.righthand.request.export;

import cn.tolim.righthand.canvas.CanvasErrorCode;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class CanvasExportService {

    private static final String MANIFEST_ENTRY = "manifest.json";
    private static final String CANVAS_ENTRY = "canvas.json";
    private static final String ASSET_DIRECTORY = "assets/";
    private static final String DEFAULT_EXTENSION = "bin";
    private static final Map<String, String> EXTENSIONS_BY_MEDIA_TYPE = Map.of(
            "image/png", "png",
            "image/jpeg", "jpg",
            "video/mp4", "mp4");

    private final CanvasRepository canvasRepository;
    private final CanvasDocumentRepository documentRepository;
    private final AssetRepository assetRepository;
    private final ObjectStorage objectStorage;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public CanvasExportService(CanvasRepository canvasRepository, CanvasDocumentRepository documentRepository,
                               AssetRepository assetRepository, ObjectStorage objectStorage,
                               ObjectMapper objectMapper, Clock clock) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.documentRepository = Validate.notNull(documentRepository, "documentRepository");
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
        this.objectStorage = Validate.notNull(objectStorage, "objectStorage");
        this.objectMapper = Validate.notNull(objectMapper, "objectMapper");
        this.clock = Validate.notNull(clock, "clock");
    }

    public byte[] export(Id canvasId) {
        Canvas canvas = canvasRepository.findById(canvasId)
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, canvasId.value()));
        CanvasDocument document = documentRepository.findByCanvasId(canvasId)
                .orElseGet(CanvasDocument::empty);
        List<StoredAsset> assets = assetRepository.findByCanvas(canvasId).stream()
                .map(asset -> new StoredAsset(asset, objectStorage.get(asset.uri())))
                .toList();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            writeJsonEntry(zip, MANIFEST_ENTRY, manifest(canvas, assets));
            writeJsonEntry(zip, CANVAS_ENTRY, new CanvasExport(canvas.version(), canvas.nodes(), canvas.edges(),
                    document.title(), document.viewport()));
            for (StoredAsset stored : assets) {
                stored.content().ifPresent(bytes -> writeEntry(zip, assetEntry(stored.asset()), bytes));
            }
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
        return buffer.toByteArray();
    }

    private ExportManifest manifest(Canvas canvas, List<StoredAsset> assets) {
        List<ManifestAsset> entries = new ArrayList<>(assets.size());
        for (StoredAsset stored : assets) {
            MediaAsset asset = stored.asset();
            entries.add(new ManifestAsset(asset.assetId().value(), asset.uri(), asset.mediaType(),
                    asset.sizeBytes(), asset.sha256(), stored.content().isPresent()));
        }
        return new ExportManifest(canvas.id().value(), canvas.version(), clock.instant().toString(), entries);
    }

    private void writeJsonEntry(ZipOutputStream zip, String name, Object value) throws IOException {
        writeEntry(zip, name, objectMapper.writeValueAsBytes(value));
    }

    private static void writeEntry(ZipOutputStream zip, String name, byte[] content) {
        try {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content);
            zip.closeEntry();
        } catch (IOException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static String assetEntry(MediaAsset asset) {
        return ASSET_DIRECTORY + asset.assetId().value() + "." + extension(asset.mediaType());
    }

    private static String extension(String mediaType) {
        String normalized = mediaType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        return EXTENSIONS_BY_MEDIA_TYPE.getOrDefault(normalized, DEFAULT_EXTENSION);
    }

    private record StoredAsset(MediaAsset asset, Optional<byte[]> content) {
    }

    public record ExportManifest(String canvasId, long version, String exportedAt, List<ManifestAsset> assets) {
    }

    public record ManifestAsset(String assetId, String uri, String mediaType, long sizeBytes, String sha256,
                                boolean included) {
    }

    record CanvasExport(long version, List<CanvasNode> nodes, List<CanvasEdge> edges, String title,
                        Map<String, Object> viewport) {
    }
}
