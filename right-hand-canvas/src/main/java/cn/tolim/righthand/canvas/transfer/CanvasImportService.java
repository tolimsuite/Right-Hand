package cn.tolim.righthand.canvas.transfer;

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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

public final class CanvasImportService {

    static final String MANIFEST_ENTRY = "manifest.json";
    static final String CANVAS_ENTRY = "canvas.json";
    static final int MAX_ENTRIES = 1024;

    private static final String ASSET_DIRECTORY = "assets/";
    private static final String SHA256 = "SHA-256";
    private static final Pattern ASSET_ENTRY = Pattern.compile(
            "^assets/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})"
                    + "\\.[A-Za-z0-9]+$");
    private static final Pattern CANONICAL_ASSET_ID = Pattern.compile(
            "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");

    private final CanvasRepository canvasRepository;
    private final CanvasDocumentRepository documentRepository;
    private final AssetRepository assetRepository;
    private final ObjectStorage objectStorage;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final long maxEntryBytes;
    private final long maxTotalBytes;

    public CanvasImportService(CanvasRepository canvasRepository, CanvasDocumentRepository documentRepository,
                               AssetRepository assetRepository, ObjectStorage objectStorage,
                               ObjectMapper objectMapper, Clock clock, long maxEntryBytes, long maxTotalBytes) {
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.documentRepository = Validate.notNull(documentRepository, "documentRepository");
        this.assetRepository = Validate.notNull(assetRepository, "assetRepository");
        this.objectStorage = Validate.notNull(objectStorage, "objectStorage");
        this.objectMapper = Validate.notNull(objectMapper, "objectMapper");
        this.clock = Validate.notNull(clock, "clock");
        this.maxEntryBytes = Validate.range(maxEntryBytes, "maxEntryBytes", 1, Long.MAX_VALUE);
        this.maxTotalBytes = Validate.range(maxTotalBytes, "maxTotalBytes", 1, Long.MAX_VALUE);
    }

    public ImportedCanvas importArchive(byte[] archive) {
        Validate.notNull(archive, "archive");
        ArchiveEntries entries = readEntries(archive);
        ImportedManifest manifest = parse(requireEntry(entries.manifest(), MANIFEST_ENTRY),
                ImportedManifest.class, MANIFEST_ENTRY);
        ImportedCanvasPayload payload = parse(requireEntry(entries.canvas(), CANVAS_ENTRY),
                ImportedCanvasPayload.class, CANVAS_ENTRY);
        requireManifest(manifest);
        requirePayload(payload);
        Validate.isTrue(manifest.version() == payload.version(),
                CanvasErrorCode.IMPORT_ARCHIVE_INVALID, "version");
        List<ImportedAsset> assets = requireAssets(manifest.assets(), entries.assets());
        CanvasDocument document = new CanvasDocument(payload.title(), payload.viewport());
        Map<Id, Id> nodeIds = remapNodeIds(payload.nodes());
        requireUniqueEdgeIds(payload.edges());
        requireEdgeEndpoints(payload.edges(), nodeIds);
        Id canvasId = Id.generate();
        Map<String, String> references = registerAssets(canvasId, assets, entries.assets());
        Canvas canvas = new Canvas(canvasId, 0, importNodes(payload.nodes(), nodeIds, references),
                importEdges(payload.edges(), nodeIds, references));
        canvasRepository.save(canvas, -1);
        documentRepository.save(canvasId, document, -1);
        return new ImportedCanvas(canvas, document);
    }

    private ArchiveEntries readEntries(byte[] archive) {
        byte[] manifest = null;
        byte[] canvas = null;
        Map<String, byte[]> assets = new LinkedHashMap<>();
        long totalBytes = 0;
        int entryCount = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                entryCount++;
                Validate.isTrue(entryCount <= MAX_ENTRIES, CanvasErrorCode.IMPORT_ARCHIVE_TOO_LARGE, MAX_ENTRIES);
                String name = entry.getName();
                byte[] content = readEntry(zip, name);
                totalBytes += content.length;
                Validate.isTrue(totalBytes <= maxTotalBytes,
                        CanvasErrorCode.IMPORT_ARCHIVE_TOO_LARGE, maxTotalBytes);
                if (MANIFEST_ENTRY.equals(name)) {
                    Validate.isTrue(manifest == null, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, name);
                    manifest = content;
                } else if (CANVAS_ENTRY.equals(name)) {
                    Validate.isTrue(canvas == null, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, name);
                    canvas = content;
                } else {
                    Matcher matcher = ASSET_ENTRY.matcher(name);
                    Validate.isTrue(matcher.matches(), CanvasErrorCode.IMPORT_ARCHIVE_INVALID, name);
                    String assetId = matcher.group(1).toLowerCase(Locale.ROOT);
                    Validate.isTrue(assets.put(assetId, content) == null,
                            CanvasErrorCode.IMPORT_ARCHIVE_INVALID, name);
                }
            }
        } catch (IOException exception) {
            throw new BizException(CanvasErrorCode.IMPORT_ARCHIVE_INVALID, exception, "archive");
        }
        return new ArchiveEntries(manifest, canvas, assets);
    }

    private byte[] readEntry(ZipInputStream zip, String name) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        long read = 0;
        for (int bytes = zip.read(chunk); bytes != -1; bytes = zip.read(chunk)) {
            read += bytes;
            Validate.isTrue(read <= maxEntryBytes, CanvasErrorCode.IMPORT_ARCHIVE_TOO_LARGE, name);
            buffer.write(chunk, 0, bytes);
        }
        return buffer.toByteArray();
    }

    private static byte[] requireEntry(byte[] content, String name) {
        Validate.isTrue(content != null, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, name);
        return content;
    }

    private <T> T parse(byte[] content, Class<T> type, String name) {
        try {
            return objectMapper.readValue(content, type);
        } catch (IOException exception) {
            throw new BizException(CanvasErrorCode.IMPORT_ARCHIVE_INVALID, exception, name);
        }
    }

    private static void requireManifest(ImportedManifest manifest) {
        Validate.isTrue(manifest != null, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, MANIFEST_ENTRY);
        requireText(manifest.canvasId(), "canvasId");
        Validate.isTrue(manifest.version() >= 0, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, "version");
        requireText(manifest.exportedAt(), "exportedAt");
    }

    private static void requirePayload(ImportedCanvasPayload payload) {
        Validate.isTrue(payload != null, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, CANVAS_ENTRY);
        Validate.isTrue(payload.nodes() != null && payload.edges() != null,
                CanvasErrorCode.IMPORT_ARCHIVE_INVALID, CANVAS_ENTRY);
        Validate.isTrue(payload.version() >= 0, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, "version");
        Validate.isTrue(payload.viewport() != null, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, "viewport");
    }

    private static String requireText(String value, String field) {
        Validate.isTrue(value != null && !value.isBlank(), CanvasErrorCode.IMPORT_ARCHIVE_INVALID, field);
        return value;
    }

    private static List<ImportedAsset> requireAssets(List<ImportedAsset> manifestAssets,
                                                     Map<String, byte[]> archived) {
        Map<String, ImportedAsset> listed = new LinkedHashMap<>();
        for (ImportedAsset asset : manifestAssets == null ? List.<ImportedAsset>of() : manifestAssets) {
            Validate.isTrue(asset != null, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, MANIFEST_ENTRY);
            String assetId = requireText(asset.assetId(), "assetId");
            Validate.isTrue(CANONICAL_ASSET_ID.matcher(assetId).matches(),
                    CanvasErrorCode.IMPORT_ARCHIVE_INVALID, "assetId");
            requireText(asset.uri(), "uri");
            requireText(asset.mediaType(), "mediaType");
            Validate.isTrue(listed.put(assetId, asset) == null,
                    CanvasErrorCode.IMPORT_ARCHIVE_INVALID, "assetId");
        }
        for (Map.Entry<String, ImportedAsset> entry : listed.entrySet()) {
            ImportedAsset asset = entry.getValue();
            byte[] content = archived.get(entry.getKey());
            if (!asset.included()) {
                Validate.isTrue(content == null, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, entry.getKey());
                continue;
            }
            Validate.isTrue(content != null, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, entry.getKey());
            Validate.isTrue(asset.sizeBytes() == content.length,
                    CanvasErrorCode.IMPORT_ARCHIVE_INVALID, entry.getKey());
            Validate.isTrue(asset.sha256() == null || asset.sha256().equals(sha256(content)),
                    CanvasErrorCode.IMPORT_ARCHIVE_INVALID, entry.getKey());
        }
        for (String archivedAssetId : archived.keySet()) {
            Validate.isTrue(listed.containsKey(archivedAssetId),
                    CanvasErrorCode.IMPORT_ARCHIVE_INVALID, ASSET_DIRECTORY + archivedAssetId);
        }
        List<ImportedAsset> included = new ArrayList<>();
        for (ImportedAsset asset : listed.values()) {
            if (asset.included()) {
                included.add(asset);
            }
        }
        return List.copyOf(included);
    }

    private Map<String, String> registerAssets(Id canvasId, List<ImportedAsset> assets,
                                               Map<String, byte[]> archived) {
        Map<String, String> references = new HashMap<>();
        for (ImportedAsset asset : assets) {
            byte[] content = archived.get(asset.assetId());
            Id assetId = Id.generate();
            String uri = objectStorage.put(content, asset.mediaType());
            assetRepository.save(new MediaAsset(assetId, null, canvasId, uri, asset.mediaType(), content.length,
                    null, null, null, sha256(content), clock.instant()));
            references.put(asset.assetId(), assetId.value());
            references.put(asset.uri(), uri);
        }
        return Map.copyOf(references);
    }

    private static Map<Id, Id> remapNodeIds(List<CanvasNode> nodes) {
        Map<Id, Id> nodeIds = new LinkedHashMap<>();
        for (CanvasNode node : nodes) {
            Validate.isTrue(node != null, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, "nodeId");
            Validate.isTrue(nodeIds.put(node.id(), Id.generate()) == null,
                    CanvasErrorCode.IMPORT_ARCHIVE_INVALID, "nodeId");
        }
        return nodeIds;
    }

    private static void requireUniqueEdgeIds(List<CanvasEdge> edges) {
        Set<Id> edgeIds = new LinkedHashSet<>();
        for (CanvasEdge edge : edges) {
            Validate.isTrue(edge != null, CanvasErrorCode.IMPORT_ARCHIVE_INVALID, "edgeId");
            Validate.isTrue(edgeIds.add(edge.id()), CanvasErrorCode.IMPORT_ARCHIVE_INVALID, "edgeId");
        }
    }

    private static void requireEdgeEndpoints(List<CanvasEdge> edges, Map<Id, Id> nodeIds) {
        for (CanvasEdge edge : edges) {
            Validate.isTrue(nodeIds.containsKey(edge.sourceNodeId())
                            && nodeIds.containsKey(edge.targetNodeId()),
                    CanvasErrorCode.IMPORT_ARCHIVE_INVALID, "edgeEndpoints");
        }
    }

    private static List<CanvasNode> importNodes(List<CanvasNode> nodes, Map<Id, Id> nodeIds,
                                                Map<String, String> references) {
        List<CanvasNode> imported = new ArrayList<>(nodes.size());
        for (CanvasNode node : nodes) {
            imported.add(new CanvasNode(nodeIds.get(node.id()), node.type(), node.x(), node.y(),
                    node.width(), node.height(), rewrite(node.data(), references)));
        }
        return imported;
    }

    private static List<CanvasEdge> importEdges(List<CanvasEdge> edges, Map<Id, Id> nodeIds,
                                                Map<String, String> references) {
        List<CanvasEdge> imported = new ArrayList<>(edges.size());
        for (CanvasEdge edge : edges) {
            imported.add(new CanvasEdge(Id.generate(), nodeIds.get(edge.sourceNodeId()),
                    nodeIds.get(edge.targetNodeId()), edge.type(), rewrite(edge.data(), references)));
        }
        return imported;
    }

    private static Map<String, Object> rewrite(Map<String, Object> data, Map<String, String> references) {
        if (references.isEmpty() || data.isEmpty()) {
            return data;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> rewritten = (Map<String, Object>) rewriteValue(data, references);
        return rewritten;
    }

    private static Object rewriteValue(Object value, Map<String, String> references) {
        if (value instanceof String text) {
            return references.getOrDefault(text, text);
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> rewritten = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                rewritten.put(String.valueOf(entry.getKey()), rewriteValue(entry.getValue(), references));
            }
            return rewritten;
        }
        if (value instanceof List<?> list) {
            List<Object> rewritten = new ArrayList<>(list.size());
            for (Object item : list) {
                rewritten.add(rewriteValue(item, references));
            }
            return rewritten;
        }
        return value;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(SHA256).digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private record ArchiveEntries(byte[] manifest, byte[] canvas, Map<String, byte[]> assets) {
    }

    private record ImportedManifest(String canvasId, long version, String exportedAt,
                                    List<ImportedAsset> assets) {
    }

    private record ImportedAsset(String assetId, String uri, String mediaType, long sizeBytes, String sha256,
                                 boolean included) {
    }

    private record ImportedCanvasPayload(long version, List<CanvasNode> nodes, List<CanvasEdge> edges,
                                         String title, Map<String, Object> viewport) {
    }

    public record ImportedCanvas(Canvas canvas, CanvasDocument document) {

        public ImportedCanvas {
            Validate.notNull(canvas, "canvas");
            Validate.notNull(document, "document");
        }
    }
}
