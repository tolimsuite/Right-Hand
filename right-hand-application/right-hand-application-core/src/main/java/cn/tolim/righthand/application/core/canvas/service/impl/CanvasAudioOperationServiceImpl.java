package cn.tolim.righthand.application.core.canvas.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasObject;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasResource;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.Workspace;
import cn.tolim.righthand.application.core.canvas.dto.CanvasAudioOperationRequest;
import cn.tolim.righthand.application.core.canvas.mapper.CanvasMapper;
import cn.tolim.righthand.application.core.canvas.service.CanvasAccessService;
import cn.tolim.righthand.application.core.canvas.service.CanvasAudioOperationService;
import cn.tolim.righthand.application.core.media.util.MediaBytesFetcher;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Date;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class CanvasAudioOperationServiceImpl implements CanvasAudioOperationService {
    private static final Set<String> OPERATIONS = Set.of("TRIM", "SPEED", "CUSTOM_SPLIT");
    private static final String SOURCE_TYPE = "AUDIO_OPERATION";
    private static final int MAX_SOURCE_BYTES = 200 * 1024 * 1024;
    private static final int FETCH_TIMEOUT_MS = 60_000;
    private static final double MIN_SEGMENT_SECONDS = 0.05;
    private static final double DURATION_TOLERANCE = 0.06;
    private static final Semaphore PROCESSING_SLOTS = new Semaphore(2);

    private final CanvasMapper canvasMapper;
    private final CanvasAccessService accessService;
    private final OssTemplate ossTemplate;
    private final CanvasFfmpegSupport ffmpegSupport;
    private final MediaUrlResolver mediaUrlResolver;
    private final RedissonClient redissonClient;
    private final TransactionTemplate transactionTemplate;

    @Override
    public Map<String, Object> operate(CanvasAudioOperationRequest request, Long userId) {
        String operation = operation(request);
        if (request == null
                || StrUtil.isBlank(request.getNodeId())
                || StrUtil.isBlank(request.getTargetNodeId())
                || StrUtil.isBlank(request.getSourceAudioUrl())
                || request.getNodeId().length() > 160
                || request.getTargetNodeId().length() > 160
                || request.getSourceAudioUrl().length() > 8192
                || (request.getProjectId() != null && request.getProjectId() <= 0)
                || request.getParameters() == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.1"));
        }
        Workspace workspace = resolveWorkspace(request, userId);
        CanvasObject sourceObject = canvasMapper.selectCanvasObject(workspace.getId(), request.getNodeId());
        if (sourceObject == null
                || !"NODE".equals(sourceObject.getObjectType())
                || !Objects.equals(sourceObject.getDeleted(), 0)) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.3"));
        }
        String sourceLocator = resolveSourceLocator(workspace, sourceObject, request.getSourceAudioUrl());
        if (sourceLocator == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.4"));
        }
        RLock lock = redissonClient.getLock(
                "canvas:audio-operation:" + workspace.getId() + ":" + userId + ":" + request.getTargetNodeId());
        boolean acquired = false;
        Path workDir = null;
        try {
            acquired = lock.tryLock(10, TimeUnit.SECONDS);
            if (!acquired) {
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.11"));
            }
            MediaBytesFetcher.Content content =
                    MediaBytesFetcher.fetchAuthorized(sourceLocator, MAX_SOURCE_BYTES, FETCH_TIMEOUT_MS);
            if (content.isEmpty() || content.truncated()) {
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.5"));
            }
            workDir = Files.createTempDirectory(
                    RightHandAppConfig.getTemporaryDirectory(), "right-hand-audio-operation-");
            Path source = workDir.resolve("source-audio");
            Files.write(source, content.bytes());
            CanvasFfmpegSupport.MediaProbe probe = ffmpegSupport.probe(source);
            if (!probe.hasAudio()) {
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.6"));
            }
            OperationPlan plan = plan(request, operation, probe.durationSeconds());
            String requestHash = requestHash(request, userId, operation, plan);
            Map<String, Object> recovered = recover(workspace, userId, requestHash, operation, plan);
            if (recovered != null) return recovered;

            boolean slot = false;
            try {
                slot = PROCESSING_SLOTS.tryAcquire(30, TimeUnit.SECONDS);
                if (!slot) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.11"));
                }
                return processAndRegister(workspace, request, userId, operation, plan, requestHash, source, workDir);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.15"));
            } finally {
                if (slot) PROCESSING_SLOTS.release();
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.16"));
        } catch (IOException error) {
            log.error(
                    Messages.get("log.application_core.canvas.service.impl.canvas_audio_operation_service_impl.1"),
                    error);
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.13"));
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) lock.unlock();
            deleteRecursively(workDir);
        }
    }

    private Workspace resolveWorkspace(CanvasAudioOperationRequest request, Long userId) {
        if (request.getProjectId() != null) {
            Workspace workspace = canvasMapper.selectWorkspaceByProject(request.getProjectId());
            if (workspace == null) {
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.2"));
            }
            accessService.requireWorkspace(workspace.getId(), userId, "OWNER", "EDITOR");
            return workspace;
        }
        List<Workspace> candidates = canvasMapper.selectWorkspacesByObjectId(request.getNodeId());
        if (candidates != null) {
            for (Workspace candidate : candidates) {
                try {
                    accessService.requireWorkspace(candidate.getId(), userId, "OWNER", "EDITOR");
                    return candidate;
                } catch (ServiceException ignored) {
                    // Try another workspace that contains an object with this id.
                }
            }
        }
        throw new ServiceException(
                Messages.get("error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.2"));
    }

    private String operation(CanvasAudioOperationRequest request) {
        if (request == null || StrUtil.isBlank(request.getOperation())) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.1"));
        }
        String operation = request.getOperation().trim().toUpperCase(Locale.ROOT);
        if (!OPERATIONS.contains(operation)) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.1"));
        }
        return operation;
    }

    private OperationPlan plan(CanvasAudioOperationRequest request, String operation, double sourceDuration) {
        CanvasAudioOperationRequest.Parameters parameters = request.getParameters();
        if ("TRIM".equals(operation)) {
            if (parameters.getClipRange() == null
                    || parameters.getClipRange().getStartSeconds() == null
                    || parameters.getClipRange().getEndSeconds() == null) {
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.7"));
            }
            double start = parameters.getClipRange().getStartSeconds();
            double end = parameters.getClipRange().getEndSeconds();
            if (!Double.isFinite(start)
                    || !Double.isFinite(end)
                    || start < 0
                    || end <= start
                    || end - start < MIN_SEGMENT_SECONDS
                    || start > sourceDuration
                    || end > sourceDuration + DURATION_TOLERANCE) {
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.8"));
            }
            end = Math.min(end, sourceDuration);
            return new OperationPlan(List.of(new Segment(start, end, end - start)), 1d, true, null);
        }
        if ("SPEED".equals(operation)) {
            Double speedValue = parameters.getSpeed();
            double speed = speedValue == null ? Double.NaN : speedValue;
            if (!Double.isFinite(speed) || speed < 0.2 || speed > 3.0) {
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.9"));
            }
            boolean preservePitch = parameters.getPreservePitch() == null || parameters.getPreservePitch();
            return new OperationPlan(
                    List.of(new Segment(0, sourceDuration, sourceDuration / speed)), speed, preservePitch, null);
        }
        List<CanvasAudioSplitInstruction.Range> ranges =
                CanvasAudioSplitInstruction.parse(parameters.getInstruction(), sourceDuration);
        List<Segment> segments = new ArrayList<>(ranges.size());
        for (CanvasAudioSplitInstruction.Range range : ranges) {
            segments.add(
                    new Segment(range.startSeconds(), range.endSeconds(), range.endSeconds() - range.startSeconds()));
        }
        return new OperationPlan(segments, 1d, true, parameters.getInstruction().trim());
    }

    private Map<String, Object> processAndRegister(
            Workspace workspace,
            CanvasAudioOperationRequest request,
            Long userId,
            String operation,
            OperationPlan plan,
            String requestHash,
            Path source,
            Path workDir) {
        List<Path> produced = new ArrayList<>();
        try {
            for (int index = 0; index < plan.segments().size(); index++) {
                Segment segment = plan.segments().get(index);
                Path output = workDir.resolve("output-" + index + ".mp3");
                List<String> arguments = ffmpegArguments(source, output, operation, plan, segment);
                ffmpegSupport.run(workDir, 600, arguments);
                if (!Files.isRegularFile(output) || Files.size(output) == 0) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.14"));
                }
                produced.add(output);
            }
            List<MultipartFile> files = new ArrayList<>(produced.size());
            List<Long> sizes = new ArrayList<>(produced.size());
            List<Double> durations = new ArrayList<>(produced.size());
            for (int index = 0; index < produced.size(); index++) {
                Segment segment = plan.segments().get(index);
                double expected = "SPEED".equals(operation)
                        ? Math.max(MIN_SEGMENT_SECONDS, segment.durationSeconds() / plan.speed())
                        : segment.durationSeconds();
                double actual = expected;
                try {
                    actual = ffmpegSupport.probe(produced.get(index)).durationSeconds();
                } catch (RuntimeException ignored) {
                    // The requested range is still a usable reported duration if probing a freshly encoded MP3 fails.
                }
                durations.add(actual > 0 && Double.isFinite(actual) ? actual : expected);
                byte[] bytes = Files.readAllBytes(produced.get(index));
                sizes.add((long) bytes.length);
                files.add(new AudioFile(
                        "audio-" + request.getTargetNodeId().replaceAll("[^A-Za-z0-9_-]", "_") + "-" + index + ".mp3",
                        bytes));
            }
            List<String> uploads = new ArrayList<>(files.size());
            try {
                for (MultipartFile file : files) {
                    String url = ossTemplate.uploadSystemGeneratedFile(file, "canvas/" + userId + "/audio-operation");
                    if (StrUtil.isBlank(url)) {
                        throw new ServiceException(Messages.get(
                                "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.12"));
                    }
                    uploads.add(url);
                }
                Map<String, Object> result = transactionTemplate.execute(status -> registerOutputs(
                        workspace, request, userId, operation, plan, requestHash, uploads, sizes, durations));
                if (result == null) {
                    throw new ServiceException(Messages.get(
                            "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.12"));
                }
                return result;
            } catch (RuntimeException error) {
                for (String url : uploads) {
                    try {
                        ossTemplate.deleteByUrl(url);
                    } catch (RuntimeException ignored) {
                        // Best-effort cleanup of generated outputs after a failed registration.
                    }
                }
                throw error;
            }
        } catch (IOException error) {
            log.error(
                    Messages.get("log.application_core.canvas.service.impl.canvas_audio_operation_service_impl.1"),
                    error);
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.13"));
        }
    }

    private List<String> ffmpegArguments(
            Path source, Path output, String operation, OperationPlan plan, Segment segment) {
        List<String> arguments = new ArrayList<>();
        if ("SPEED".equals(operation)) {
            arguments.add("-i");
            arguments.add(source.toString());
            arguments.add("-vn");
            arguments.add("-map");
            arguments.add("0:a:0");
            arguments.add("-filter:a");
            if (plan.preservePitch()) {
                arguments.add(atempoChain(plan.speed()));
            } else {
                long rate = Math.round(48000d * plan.speed());
                arguments.add("aresample=48000,asetrate=" + rate + ",aresample=48000");
            }
        } else {
            arguments.add("-ss");
            arguments.add(seconds(segment.startSeconds()));
            arguments.add("-t");
            arguments.add(seconds(segment.endSeconds() - segment.startSeconds()));
            arguments.add("-i");
            arguments.add(source.toString());
            arguments.add("-vn");
            arguments.add("-map");
            arguments.add("0:a:0");
        }
        arguments.add("-c:a");
        arguments.add("libmp3lame");
        arguments.add("-q:a");
        arguments.add("2");
        arguments.add("-f");
        arguments.add("mp3");
        arguments.add(output.toString());
        return arguments;
    }

    private static String atempoChain(double speed) {
        List<Double> factors = new ArrayList<>();
        double remaining = speed;
        while (remaining > 2.0) {
            factors.add(2.0);
            remaining /= 2.0;
        }
        while (remaining < 0.5) {
            factors.add(0.5);
            remaining /= 0.5;
        }
        if (Math.abs(remaining - 1.0) > 1e-9 || factors.isEmpty()) factors.add(remaining);
        List<String> values = new ArrayList<>(factors.size());
        for (double factor : factors) values.add(String.format(Locale.ROOT, "%.6f", factor));
        return String.join(",", values.stream().map(value -> "atempo=" + value).toList());
    }

    private static String seconds(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private Map<String, Object> registerOutputs(
            Workspace workspace,
            CanvasAudioOperationRequest request,
            Long userId,
            String operation,
            OperationPlan plan,
            String requestHash,
            List<String> uploads,
            List<Long> sizes,
            List<Double> durations) {
        List<Map<String, Object>> outputs = new ArrayList<>(uploads.size());
        for (int index = 0; index < uploads.size(); index++) {
            String upload = uploads.get(index);
            if (StrUtil.isBlank(upload)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.12"));
            }
            Segment segment = plan.segments().get(index);
            JSONObject metadata = new JSONObject();
            metadata.put("operation", operation);
            metadata.put("requestHash", requestHash);
            metadata.put("index", index);
            metadata.put("startSeconds", segment.startSeconds());
            metadata.put("endSeconds", segment.endSeconds());
            metadata.put("durationSeconds", durations.get(index));
            metadata.put("speed", plan.speed());
            metadata.put("preservePitch", plan.preservePitch());
            if (plan.instruction() != null) metadata.put("instruction", plan.instruction());
            CanvasResource resource = new CanvasResource();
            resource.setProjectId(workspace.getProjectId());
            resource.setWorkspaceId(workspace.getId());
            resource.setOwnerUserId(userId);
            resource.setSourceType(SOURCE_TYPE);
            resource.setSourceId(sourceId(workspace, userId, requestHash, index));
            resource.setMediaType("AUDIO");
            resource.setStorageUrl(upload);
            resource.setFileSize(sizes.get(index));
            resource.setMimeType("audio/mpeg");
            resource.setMetadataJson(JSON.toJSONString(metadata));
            resource.setStatus("ACTIVE");
            resource.setCreateTime(new Date());
            resource.setUpdateTime(new Date());
            if (canvasMapper.insertCanvasResource(resource) != 1) {
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.12"));
            }
            outputs.add(outputView(resource, durations.get(index)));
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("operation", operation);
        response.put("outputs", outputs);
        return response;
    }

    private Map<String, Object> recover(
            Workspace workspace, Long userId, String requestHash, String operation, OperationPlan plan) {
        List<CanvasResource> existing = new ArrayList<>();
        for (int index = 0; index < plan.segments().size(); index++) {
            CanvasResource resource = canvasMapper.selectCanvasResourceBySource(
                    workspace.getId(), SOURCE_TYPE, sourceId(workspace, userId, requestHash, index));
            if (resource != null) existing.add(resource);
        }
        if (existing.isEmpty()) return null;
        if (existing.size() != plan.segments().size()) {
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.11"));
        }
        List<Map<String, Object>> outputs = new ArrayList<>(existing.size());
        for (CanvasResource resource : existing) {
            JSONObject metadata = JSON.parseObject(resource.getMetadataJson());
            if (!Objects.equals(resource.getOwnerUserId(), userId)
                    || metadata == null
                    || !Objects.equals(metadata.getString("requestHash"), requestHash)
                    || !"AUDIO".equals(resource.getMediaType())) {
                throw new ServiceException(Messages.get(
                        "error.application_core.canvas.service.impl.canvas_audio_operation_service_impl.11"));
            }
            outputs.add(outputView(resource, metadata.getDoubleValue("durationSeconds")));
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("operation", operation);
        response.put("outputs", outputs);
        return response;
    }

    private Map<String, Object> outputView(CanvasResource resource, double durationSeconds) {
        String url = mediaUrlResolver.toFullUrl(resource.getStorageUrl());
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("resourceId", Long.toString(resource.getId()));
        output.put("audioUrl", url);
        output.put("resourceUrl", url);
        output.put("durationSeconds", durationSeconds);
        output.put("recordId", resource.getId());
        return output;
    }

    private String resolveSourceLocator(Workspace workspace, CanvasObject sourceObject, String requestedUrl) {
        JSONObject content;
        try {
            content = JSON.parseObject(sourceObject.getContentJson());
        } catch (RuntimeException error) {
            return null;
        }
        if (content == null) return null;
        JSONObject metadata = content.getJSONObject("metadata");
        JSONObject studio = metadata == null ? null : metadata.getJSONObject("studioData");
        String nodeType = content.getString("nodeType");
        boolean audioNode = (studio != null
                        && ("voice".equals(studio.getString("kind")) || "audio".equals(studio.getString("mediaKind"))))
                || (nodeType != null && Set.of("AUDIO", "VOICE", "MUSIC").contains(nodeType.toUpperCase(Locale.ROOT)));
        if (!audioNode) return null;
        LinkedHashSet<String> rawResourceIds = new LinkedHashSet<>();
        collectIds(content.getJSONArray("resourceIds"), rawResourceIds);
        if (studio != null) collectIds(studio.getJSONArray("canvasResourceIds"), rawResourceIds);
        List<Long> resourceIds = new ArrayList<>();
        for (String id : rawResourceIds) {
            try {
                long value = Long.parseLong(id);
                if (value > 0) resourceIds.add(value);
            } catch (NumberFormatException ignored) {
                // Ignore malformed legacy ids; they cannot identify an authorized resource.
            }
        }
        if (!resourceIds.isEmpty()) {
            List<CanvasResource> resources = canvasMapper.selectCanvasResources(workspace.getId(), resourceIds);
            if (resources != null) {
                for (CanvasResource resource : resources) {
                    if ("AUDIO".equals(resource.getMediaType()) && sameMedia(resource.getStorageUrl(), requestedUrl)) {
                        return resource.getStorageUrl();
                    }
                }
            }
        }
        if (studio != null) {
            for (String key : List.of("mediaUrl", "audioUrl")) {
                String candidate = studio.getString(key);
                if (sameMedia(candidate, requestedUrl)) return candidate;
            }
        }
        String contentUrl = content.getString("mediaUrl");
        if (sameMedia(contentUrl, requestedUrl)) return contentUrl;
        return null;
    }

    private static void collectIds(JSONArray array, Set<String> target) {
        if (array == null) return;
        for (Object value : array) {
            if (value == null) continue;
            String id = String.valueOf(value);
            if (!id.isBlank()) target.add(id);
        }
    }

    private static boolean sameMedia(String left, String right) {
        if (StrUtil.isBlank(left) || StrUtil.isBlank(right)) return false;
        String a = mediaIdentity(left);
        String b = mediaIdentity(right);
        return !a.isEmpty() && a.equals(b);
    }

    private static String mediaIdentity(String value) {
        String trimmed = value.trim();
        try {
            URI uri = URI.create(trimmed);
            String path = uri.getPath();
            if (path != null && !path.isBlank()) return path;
        } catch (IllegalArgumentException ignored) {
            // Relative storage paths are compared verbatim below.
        }
        return trimmed;
    }

    private String requestHash(CanvasAudioOperationRequest request, Long userId, String operation, OperationPlan plan) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("actor", userId);
        input.put("projectId", request.getProjectId());
        input.put("nodeId", request.getNodeId());
        input.put("targetNodeId", request.getTargetNodeId());
        input.put("operation", operation);
        input.put("sourceAudioUrl", mediaIdentity(request.getSourceAudioUrl()));
        List<Map<String, Object>> segments = new ArrayList<>();
        for (Segment segment : plan.segments()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("start", segment.startSeconds());
            item.put("end", segment.endSeconds());
            segments.add(item);
        }
        input.put("segments", segments);
        input.put("speed", plan.speed());
        input.put("preservePitch", plan.preservePitch());
        input.put("instruction", plan.instruction());
        return sha256(JSON.toJSONString(input));
    }

    private static long sourceId(Workspace workspace, Long userId, String hash, int index) {
        String value = workspace.getId() + ":" + userId + ":" + hash + ":" + index;
        return Long.parseUnsignedLong(sha256(value).substring(0, 15), 16) + 1;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private static void deleteRecursively(Path directory) {
        if (directory == null) return;
        try (var paths = Files.walk(directory)) {
            paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best-effort cleanup of the per-operation temporary directory.
                }
            });
        } catch (IOException ignored) {
            // Best-effort cleanup of the per-operation temporary directory.
        }
    }

    private record Segment(double startSeconds, double endSeconds, double durationSeconds) {}

    private record OperationPlan(List<Segment> segments, double speed, boolean preservePitch, String instruction) {}

    private record AudioFile(String name, byte[] bytes) implements MultipartFile {
        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getOriginalFilename() {
            return name;
        }

        @Override
        public String getContentType() {
            return "audio/mpeg";
        }

        @Override
        public boolean isEmpty() {
            return bytes.length == 0;
        }

        @Override
        public long getSize() {
            return bytes.length;
        }

        @Override
        public byte[] getBytes() {
            return bytes;
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(bytes);
        }

        @Override
        public void transferTo(File destination) throws IOException {
            Files.write(destination.toPath(), bytes);
        }
    }
}
