package cn.tolim.righthand.application.core.canvas.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasResource;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.Workspace;
import cn.tolim.righthand.application.core.canvas.dto.CanvasSmartEditComposeRequests;
import cn.tolim.righthand.application.core.canvas.dto.CanvasSmartEditComposeRequests.Clip;
import cn.tolim.righthand.application.core.canvas.dto.CanvasSmartEditComposeRequests.OverlayRect;
import cn.tolim.righthand.application.core.canvas.dto.CanvasSmartEditComposeRequests.Subtitle;
import cn.tolim.righthand.application.core.canvas.dto.CanvasSmartEditComposeRequests.TextItem;
import cn.tolim.righthand.application.core.canvas.dto.CanvasSmartEditComposeRequests.Transition;
import cn.tolim.righthand.application.core.canvas.mapper.CanvasMapper;
import cn.tolim.righthand.application.core.canvas.service.CanvasAccessService;
import cn.tolim.righthand.application.core.canvas.service.CanvasSmartEditComposeService;
import cn.tolim.righthand.application.core.media.util.MediaBytesFetcher;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.integration.oss.core.OssTemplate;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RScoredSortedSet;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class CanvasSmartEditComposeServiceImpl implements CanvasSmartEditComposeService {
    private static final String KEY_PREFIX = "right-hand:canvas:smart-edit:";
    private static final Duration JOB_TTL = Duration.ofDays(7);
    private static final Set<String> TRACKS = Set.of("video", "overlay", "audio");
    private static final Set<String> TRANSITIONS = Set.of("cut", "fade", "dissolve", "wipe");
    private static final Set<String> TRACK_NAMES = Set.of("video", "overlay", "audio", "subtitle", "text");
    private static final Set<String> ANIMATIONS = Set.of("none", "fade", "slide");
    private static final int MAX_CLIPS = 80;
    private static final int MAX_TEXTS = 200;
    private static final int MAX_DRAWS = 600;
    private static final int MAX_SOURCE_BYTES = 700 * 1024 * 1024;
    private static final int FETCH_TIMEOUT_MS = 180_000;
    private static final double DURATION_TOLERANCE = 0.25;
    private static final double MIN_CLIP_SECONDS = 0.02;

    private final CanvasMapper canvasMapper;
    private final CanvasAccessService accessService;
    private final CanvasFfmpegSupport ffmpegSupport;
    private final OssTemplate ossTemplate;
    private final MediaUrlResolver mediaUrlResolver;
    private final RedissonClient redissonClient;
    private final TransactionTemplate transactionTemplate;

    private final ConcurrentHashMap<String, Object> guards = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Future<?>> futures = new ConcurrentHashMap<>();
    private ExecutorService executor;

    @PostConstruct
    public void startExecutor() {
        executor = Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "canvas-smart-edit-compose");
            thread.setDaemon(true);
            return thread;
        });
    }

    @PreDestroy
    public void stopExecutor() {
        if (executor != null) executor.shutdownNow();
    }

    @Override
    public Map<String, Object> submit(CanvasSmartEditComposeRequests.Submit request, Long userId) {
        if (request == null
                || request.getProjectId() == null
                || request.getProjectId() <= 0
                || StrUtil.isBlank(request.getNodeId())
                || StrUtil.isBlank(request.getOperationId())
                || StrUtil.isBlank(request.getFingerprint())) {
            throw error(1);
        }
        Workspace workspace = workspaceOrThrow(request.getProjectId());
        accessService.requireWorkspace(workspace.getId(), userId, "OWNER", "EDITOR");
        validate(request, workspace);
        String operationId = request.getOperationId().trim();
        String operationKey = KEY_PREFIX + "op:" + request.getProjectId() + ":" + userId + ":" + sha256(operationId);
        String nodeKey = KEY_PREFIX + "node:" + request.getProjectId() + ":" + request.getNodeId();
        RLock lock = redissonClient.getLock(
                "canvas:smart-edit:submit:" + request.getProjectId() + ":" + request.getNodeId());
        boolean acquired = false;
        try {
            acquired = lock.tryLock(10, TimeUnit.SECONDS);
            if (!acquired) throw error(1);
            RBucket<String> operationBucket = redissonClient.getBucket(operationKey);
            String existingId = operationBucket.get();
            if (existingId != null) {
                JSONObject existing = loadJob(existingId);
                if (existing != null) return submitResponse(requireSameScope(existing, request, userId));
                operationBucket.delete();
            }
            RBucket<String> nodeBucket = redissonClient.getBucket(nodeKey);
            String pendingId = nodeBucket.get();
            if (pendingId != null) {
                JSONObject pending = loadJob(pendingId);
                if (pending != null && active(pending.getString("status"))) {
                    return submitResponse(requireSameScope(pending, request, userId));
                }
                nodeBucket.delete();
            }
            String jobId = String.valueOf(IdWorker.getId());
            JSONObject job = new JSONObject();
            job.put("jobId", jobId);
            job.put("projectId", String.valueOf(request.getProjectId()));
            job.put("workspaceId", String.valueOf(workspace.getId()));
            job.put("userId", userId);
            job.put("nodeId", request.getNodeId());
            job.put("operationId", operationId);
            job.put("fingerprint", request.getFingerprint());
            job.put("status", "queued");
            job.put("progress", 0);
            job.put("createTime", System.currentTimeMillis());
            job.put("payload", JSON.parseObject(JSON.toJSONString(request)));
            saveJob(job);
            operationBucket.set(jobId);
            operationBucket.expire(JOB_TTL);
            nodeBucket.set(jobId);
            nodeBucket.expire(JOB_TTL);
            RScoredSortedSet<String> index =
                    redissonClient.getScoredSortedSet(KEY_PREFIX + "project:" + request.getProjectId());
            index.add(System.currentTimeMillis(), jobId);
            index.expire(JOB_TTL);
            futures.put(jobId, executor.submit(() -> runJob(jobId)));
            return submitResponse(job);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw error(1);
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    @Override
    public Map<String, Object> list(Long projectId, Long userId) {
        if (projectId == null || projectId <= 0) throw error(1);
        Workspace workspace = workspaceOrThrow(projectId);
        accessService.requireWorkspace(workspace.getId(), userId, "OWNER", "EDITOR", "VIEWER");
        RScoredSortedSet<String> index = redissonClient.getScoredSortedSet(KEY_PREFIX + "project:" + projectId);
        Collection<String> ids = index.readAll();
        List<JSONObject> jobs = new ArrayList<>();
        for (String id : ids) {
            JSONObject job = loadJob(id);
            if (job != null && String.valueOf(projectId).equals(job.getString("projectId"))) jobs.add(job);
        }
        jobs.sort(Comparator.comparingLong((JSONObject job) -> job.getLongValue("createTime"))
                .reversed());
        List<Map<String, Object>> views = new ArrayList<>();
        for (int i = 0; i < Math.min(100, jobs.size()); i++) views.add(jobView(jobs.get(i)));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jobs", views);
        return result;
    }

    @Override
    public Map<String, Object> cancel(CanvasSmartEditComposeRequests.Cancel request, Long userId) {
        if (request == null
                || request.getProjectId() == null
                || request.getProjectId() <= 0
                || StrUtil.isBlank(request.getJobId())
                || StrUtil.isBlank(request.getNodeId())) {
            throw error(1);
        }
        Workspace workspace = workspaceOrThrow(request.getProjectId());
        accessService.requireWorkspace(workspace.getId(), userId, "OWNER", "EDITOR");
        String jobId = request.getJobId();
        synchronized (guard(jobId)) {
            JSONObject job = loadJob(jobId);
            if (job == null
                    || !String.valueOf(request.getProjectId()).equals(job.getString("projectId"))
                    || !request.getNodeId().equals(job.getString("nodeId"))) {
                throw error(10);
            }
            String status = job.getString("status");
            if (!active(status)) {
                Map<String, Object> current = new LinkedHashMap<>();
                current.put("status", status);
                return current;
            }
            job.put("status", "cancelled");
            saveJob(job);
            RBucket<String> nodeBucket =
                    redissonClient.getBucket(KEY_PREFIX + "node:" + request.getProjectId() + ":" + request.getNodeId());
            if (jobId.equals(nodeBucket.get())) nodeBucket.delete();
            Future<?> future = futures.get(jobId);
            if (future != null) future.cancel(true);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "cancelled");
            return result;
        }
    }

    private void runJob(String jobId) {
        Path workDir = null;
        try {
            JSONObject job = loadJob(jobId);
            if (job == null || !"queued".equals(job.getString("status"))) return;
            if (!activeProgress(jobId, 5)) return;
            CanvasSmartEditComposeRequests.Submit request =
                    job.getObject("payload", CanvasSmartEditComposeRequests.Submit.class);
            if (request == null) throw error(9);
            Workspace workspace = canvasMapper.selectWorkspaceByProject(request.getProjectId());
            if (workspace == null) throw error(2);
            Validated validated = validate(request, workspace);
            long userId = job.getLongValue("userId");
            workDir = Files.createTempDirectory(
                    RightHandAppConfig.getTemporaryDirectory(), "right-hand-smart-edit-compose-");
            Map<Long, Path> files = new HashMap<>();
            Map<Long, CanvasFfmpegSupport.MediaProbe> probes = new HashMap<>();
            for (ClipSpec clip : validated.clips()) {
                if (!files.containsKey(clip.resourceId())) {
                    MediaBytesFetcher.Content content = MediaBytesFetcher.fetchAuthorized(
                            clip.resource().getStorageUrl(), MAX_SOURCE_BYTES, FETCH_TIMEOUT_MS);
                    if (content.isEmpty() || content.truncated()) throw error(15);
                    Path file = workDir.resolve("source-" + files.size());
                    Files.write(file, content.bytes());
                    files.put(clip.resourceId(), file);
                    probes.put(clip.resourceId(), ffmpegSupport.probe(file));
                }
                CanvasFfmpegSupport.MediaProbe probe = probes.get(clip.resourceId());
                if (probe == null || clip.rangeEnd() > probe.durationSeconds() + DURATION_TOLERANCE) throw error(3);
                if ("audio".equals(clip.track()) && !probe.hasAudio()) throw error(4);
            }
            if (!activeProgress(jobId, 25)) return;
            List<Draw> draws = prepareDraws(validated, workDir);
            String fontName = "font.ttf";
            if (!draws.isEmpty()) {
                String fontFile = ffmpegSupport.fontFile();
                if (fontFile == null) throw error(11);
                copyFont(Path.of(fontFile), workDir.resolve(fontName));
            }
            String graph = buildGraph(validated, probes, draws, fontName);
            if (!activeProgress(jobId, 35)) return;
            List<String> arguments = new ArrayList<>();
            for (ClipSpec clip : validated.clips()) {
                arguments.add("-ss");
                arguments.add(seconds(clip.rangeStart()));
                arguments.add("-t");
                arguments.add(seconds(clip.duration()));
                arguments.add("-i");
                arguments.add(files.get(clip.resourceId()).getFileName().toString());
            }
            arguments.add("-filter_complex");
            arguments.add(graph);
            arguments.add("-map");
            arguments.add("[vfinal]");
            arguments.add("-map");
            arguments.add("[aout]");
            arguments.add("-t");
            arguments.add(seconds(validated.duration()));
            arguments.add("-r");
            arguments.add("30");
            arguments.add("-c:v");
            arguments.add("libx264");
            arguments.add("-preset");
            arguments.add("veryfast");
            arguments.add("-crf");
            arguments.add("23");
            arguments.add("-pix_fmt");
            arguments.add("yuv420p");
            arguments.add("-c:a");
            arguments.add("aac");
            arguments.add("-b:a");
            arguments.add("192k");
            arguments.add("-movflags");
            arguments.add("+faststart");
            arguments.add("output.mp4");
            long timeoutSeconds = Math.max(120L, Math.min(3600L, (long) (validated.duration() * 6) + 120L));
            ffmpegSupport.run(workDir, timeoutSeconds, arguments);
            Path output = workDir.resolve("output.mp4");
            if (!Files.isRegularFile(output) || Files.size(output) == 0L) throw error(9);
            if (!activeProgress(jobId, 80)) return;
            if (isCancelled(jobId)) return;
            byte[] bytes = Files.readAllBytes(output);
            MultipartFile uploadFile = new VideoFile("smart-edit-" + jobId + ".mp4", bytes);
            String uploadUrl =
                    ossTemplate.uploadSystemGeneratedFile(uploadFile, "canvas/" + userId + "/smart-edit-compose");
            if (StrUtil.isBlank(uploadUrl)) throw error(12);
            if (isCancelled(jobId)) {
                ossTemplate.deleteByUrl(uploadUrl);
                return;
            }
            CanvasResource[] saved = new CanvasResource[1];
            try {
                transactionTemplate.executeWithoutResult(status ->
                        saved[0] = register(workspace, request, userId, jobId, uploadUrl, bytes.length, validated));
            } catch (RuntimeException failure) {
                ossTemplate.deleteByUrl(uploadUrl);
                throw failure;
            }
            if (saved[0] == null) throw error(12);
            finishJob(jobId, true, String.valueOf(saved[0].getId()), uploadUrl, null);
        } catch (Throwable error) {
            if (isCancelled(jobId)) return;
            String message = error instanceof ServiceException
                    ? error.getMessage()
                    : Messages.get(
                            "error.application_core.canvas.service.impl.canvas_smart_edit_compose_service_impl.9");
            log.error(
                    Messages.get(
                            "log.application_core.canvas.service.impl.canvas_smart_edit_compose_service_impl.1",
                            jobId,
                            message),
                    error);
            finishJob(jobId, false, null, null, message);
            if (error instanceof InterruptedException) Thread.currentThread().interrupt();
        } finally {
            futures.remove(jobId);
            deleteRecursively(workDir);
        }
    }

    private CanvasResource register(
            Workspace workspace,
            CanvasSmartEditComposeRequests.Submit request,
            long userId,
            String jobId,
            String uploadUrl,
            long fileSize,
            Validated validated) {
        JSONObject metadata = new JSONObject();
        metadata.put("jobId", jobId);
        metadata.put("nodeId", request.getNodeId());
        metadata.put("operationId", request.getOperationId());
        metadata.put("fingerprint", request.getFingerprint());
        metadata.put("width", validated.width());
        metadata.put("height", validated.height());
        metadata.put("durationSeconds", validated.duration());
        metadata.put("clipCount", validated.clips().size());
        CanvasResource resource = new CanvasResource();
        resource.setProjectId(workspace.getProjectId());
        resource.setWorkspaceId(workspace.getId());
        resource.setOwnerUserId(userId);
        resource.setSourceType("SMART_EDIT_COMPOSE");
        resource.setSourceId(sourceId(workspace.getId(), userId, jobId, 0));
        resource.setMediaType("VIDEO");
        resource.setStorageUrl(uploadUrl);
        resource.setFileSize(fileSize);
        resource.setMimeType("video/mp4");
        resource.setMetadataJson(JSON.toJSONString(metadata));
        resource.setStatus("ACTIVE");
        resource.setCreateTime(new Date());
        resource.setUpdateTime(new Date());
        if (canvasMapper.insertCanvasResource(resource) != 1) throw error(12);
        return resource;
    }

    private String buildGraph(
            Validated validated, Map<Long, CanvasFfmpegSupport.MediaProbe> probes, List<Draw> draws, String fontName) {
        int width = validated.width();
        int height = validated.height();
        List<ClipSpec> clips = validated.clips();
        StringBuilder graph = new StringBuilder();
        graph.append("color=c=black:s=")
                .append(width)
                .append("x")
                .append(height)
                .append(":r=30:d=")
                .append(seconds(validated.duration()))
                .append("[base];");
        for (int i = 0; i < clips.size(); i++) {
            ClipSpec clip = clips.get(i);
            if ("audio".equals(clip.track())) continue;
            if ("video".equals(clip.track())) {
                graph.append("[")
                        .append(i)
                        .append(":v]fps=30,scale=")
                        .append(width)
                        .append(":")
                        .append(height)
                        .append(":force_original_aspect_ratio=decrease,pad=")
                        .append(width)
                        .append(":")
                        .append(height)
                        .append(":(ow-iw)/2:(oh-ih)/2:color=black,setsar=1,setpts=PTS-STARTPTS+")
                        .append(seconds(clip.timelineStart()))
                        .append("/TB");
                appendFades(graph, clip, clips, validated.duration());
                graph.append(",format=yuv420p[v").append(i).append("];");
            } else {
                OverlayRect rect = clip.overlayRect();
                int rx = round(rect.getX() * width);
                int ry = round(rect.getY() * height);
                int rw = Math.max(2, round(rect.getW() * width));
                int rh = Math.max(2, round(rect.getH() * height));
                graph.append("[")
                        .append(i)
                        .append(":v]fps=30,scale=")
                        .append(rw)
                        .append(":")
                        .append(rh)
                        .append(":force_original_aspect_ratio=decrease,setsar=1,setpts=PTS-STARTPTS+")
                        .append(seconds(clip.timelineStart()))
                        .append("/TB");
                Double transitionSeconds =
                        clip.transition() == null ? null : clip.transition().getDurationSeconds();
                if (transitionSeconds != null && transitionSeconds > 0) {
                    double fade = Math.min(transitionSeconds, clip.duration());
                    graph.append(",format=rgba,fade=t=out:st=")
                            .append(seconds(clip.timelineStart() + clip.duration() - fade))
                            .append(":d=")
                            .append(seconds(fade))
                            .append(":alpha=1");
                }
                graph.append("[v").append(i).append("];");
            }
        }
        String current = "[base]";
        int visual = 0;
        for (int i = 0; i < clips.size(); i++) {
            ClipSpec clip = clips.get(i);
            if ("audio".equals(clip.track())) continue;
            double start = clip.timelineStart();
            double end = start + clip.duration();
            String next = "overlay-" + visual;
            if ("video".equals(clip.track())) {
                graph.append(current)
                        .append("[v")
                        .append(i)
                        .append("]overlay=x=0:y=0:enable='between(t,")
                        .append(seconds(start))
                        .append(",")
                        .append(seconds(end))
                        .append(")':eof_action=pass:shortest=0[")
                        .append(next)
                        .append("];");
            } else {
                OverlayRect rect = clip.overlayRect();
                int rx = round(rect.getX() * width);
                int ry = round(rect.getY() * height);
                int rw = Math.max(2, round(rect.getW() * width));
                int rh = Math.max(2, round(rect.getH() * height));
                graph.append(current)
                        .append("[v")
                        .append(i)
                        .append("]overlay=x=")
                        .append(rx)
                        .append("+(")
                        .append(rw)
                        .append("-overlay_w)/2:y=")
                        .append(ry)
                        .append("+(")
                        .append(rh)
                        .append("-overlay_h)/2:enable='between(t,")
                        .append(seconds(start))
                        .append(",")
                        .append(seconds(end))
                        .append(")':eof_action=pass:shortest=0[")
                        .append(next)
                        .append("];");
            }
            current = "[" + next + "]";
            visual++;
        }
        graph.append(current).append("format=yuv420p[vpre];");
        int drawIndex = 0;
        String video = "[vpre]";
        for (Draw draw : draws) {
            String label = "[draw-" + drawIndex + "]";
            graph.append(video)
                    .append("drawtext=fontfile=")
                    .append(fontName)
                    .append(":textfile=")
                    .append(draw.textFile())
                    .append(":expansion=none:fontsize=")
                    .append(draw.fontSize())
                    .append(":fontcolor=")
                    .append(draw.color())
                    .append(":x=")
                    .append(draw.xExpr())
                    .append(":y=")
                    .append(draw.yExpr());
            if (draw.border() > 0) {
                graph.append(":borderw=").append(draw.border()).append(":bordercolor=black");
            }
            if (draw.alphaExpr() != null) {
                graph.append(":alpha='").append(draw.alphaExpr()).append("'");
            }
            graph.append(":enable='between(t,")
                    .append(seconds(draw.start()))
                    .append(",")
                    .append(seconds(draw.end()))
                    .append(")'")
                    .append(label)
                    .append(";");
            video = label;
            drawIndex++;
        }
        graph.append(video).append("null[vfinal];");
        int audioCount = 0;
        for (int i = 0; i < clips.size(); i++) {
            ClipSpec clip = clips.get(i);
            if (clip.volume() <= 0) continue;
            CanvasFfmpegSupport.MediaProbe probe = probes.get(clip.resourceId());
            if (probe == null || !probe.hasAudio()) continue;
            long delay = Math.max(0L, Math.round(clip.timelineStart() * 1000));
            graph.append("[")
                    .append(i)
                    .append(
                            ":a]asetpts=PTS-STARTPTS,aresample=48000,aformat=sample_fmts=fltp:channel_layouts=stereo,volume=")
                    .append(seconds(clip.volume()))
                    .append(",adelay=")
                    .append(delay)
                    .append("|")
                    .append(delay)
                    .append("[a")
                    .append(i)
                    .append("];");
            audioCount++;
        }
        List<Integer> audioIndexes = new ArrayList<>();
        for (int i = 0; i < clips.size(); i++) {
            ClipSpec clip = clips.get(i);
            if (clip.volume() <= 0) continue;
            CanvasFfmpegSupport.MediaProbe probe = probes.get(clip.resourceId());
            if (probe != null && probe.hasAudio()) audioIndexes.add(i);
        }
        if (audioCount == 0) {
            graph.append("anullsrc=r=48000:cl=stereo,atrim=duration=")
                    .append(seconds(validated.duration()))
                    .append(",asetpts=PTS-STARTPTS[aout]");
        } else if (audioCount == 1) {
            graph.append("[a")
                    .append(audioIndexes.get(0))
                    .append("]apad,atrim=duration=")
                    .append(seconds(validated.duration()))
                    .append(",alimiter=limit=0.95[aout]");
        } else {
            for (Integer index : audioIndexes) graph.append("[a").append(index).append("]");
            graph.append("amix=inputs=")
                    .append(audioCount)
                    .append(":duration=longest:dropout_transition=0:normalize=0,apad,atrim=duration=")
                    .append(seconds(validated.duration()))
                    .append(",alimiter=limit=0.95[aout]");
        }
        return graph.toString();
    }

    private void appendFades(StringBuilder graph, ClipSpec clip, List<ClipSpec> clips, double duration) {
        double start = clip.timelineStart();
        double end = start + clip.duration();
        Transition transition = clip.transition();
        if (transition != null) {
            String type = transition.getType() == null ? "cut" : transition.getType();
            double value = transition.getDurationSeconds() == null ? 0 : transition.getDurationSeconds();
            if (!"cut".equals(type) && value > 0) {
                double fade = Math.min(value, clip.duration());
                if ("fade".equals(type)) {
                    fade = Math.min(fade, Math.max(0.05, clip.duration() / 2d));
                    graph.append(",fade=t=out:st=")
                            .append(seconds(Math.max(start, end - fade)))
                            .append(":d=")
                            .append(seconds(fade));
                } else {
                    graph.append(",fade=t=out:st=")
                            .append(seconds(Math.max(start, end - fade)))
                            .append(":d=")
                            .append(seconds(fade));
                }
            }
        }
        for (ClipSpec other : clips) {
            if (other == clip || !"video".equals(other.track())) continue;
            double otherEnd = other.timelineStart() + other.duration();
            if (Math.abs(otherEnd - start) > 0.001) continue;
            Transition previous = other.transition();
            if (previous == null
                    || !"fade".equals(previous.getType())
                    || previous.getDurationSeconds() == null
                    || previous.getDurationSeconds() <= 0) continue;
            double fade = Math.min(clip.duration(), Math.max(0.05, previous.getDurationSeconds() / 2d));
            graph.append(",fade=t=in:st=").append(seconds(start)).append(":d=").append(seconds(fade));
            break;
        }
    }

    private List<Draw> prepareDraws(Validated validated, Path workDir) throws IOException {
        List<Draw> draws = new ArrayList<>();
        int width = validated.width();
        int height = validated.height();
        int counter = 0;
        for (SubtitleSpec subtitle : validated.subtitles()) {
            int fontSize = Math.max(8, (int) Math.round(width / 40d));
            int maxChars = Math.max(1, (int) Math.floor(width * 0.84 / fontSize));
            List<String> lines = wrap(subtitle.text(), maxChars);
            int lineHeight = Math.max(8, (int) Math.round(fontSize * 1.35));
            int totalHeight = lineHeight * lines.size();
            int top = (int) Math.round(height * 0.78 + (height * 0.16 - totalHeight) / 2d);
            int border = Math.max(2, (int) Math.round(fontSize * 0.06));
            for (int i = 0; i < lines.size(); i++) {
                String file = "text-" + (counter++) + ".txt";
                Files.writeString(workDir.resolve(file), lines.get(i), StandardCharsets.UTF_8);
                draws.add(new Draw(
                        file,
                        fontSize,
                        "0xFFFFFF",
                        subtitle.start(),
                        subtitle.start() + subtitle.duration(),
                        "(w-text_w)/2",
                        String.valueOf(top + i * lineHeight),
                        null,
                        border));
                if (draws.size() > MAX_DRAWS) throw error(7);
            }
        }
        for (TextSpec text : validated.texts()) {
            int fontSize = Math.max(8, (int) Math.round(text.fontSize() * width / 1280d));
            int x = round(text.rect().getX() * width);
            int y = round(text.rect().getY() * height);
            int boxWidth = Math.max(1, round(text.rect().getW() * width));
            int boxHeight = Math.max(1, round(text.rect().getH() * height));
            int maxChars = Math.max(1, (int) Math.floor(boxWidth / Math.max(1d, fontSize * 1d)));
            List<String> lines = wrap(text.text(), maxChars);
            int lineHeight = Math.max(8, (int) Math.round(fontSize * 1.35));
            int totalHeight = lineHeight * lines.size();
            int top = (int) Math.round(y + (boxHeight - totalHeight) / 2d);
            String alpha = null;
            if ("fade".equals(text.animation())) {
                double edge = Math.min(0.4, text.duration() / 2d);
                if (edge > 0.01) {
                    alpha = String.format(
                            Locale.ROOT,
                            "min(1,max(0,min((t-%.3f)/%.3f,(%.3f-t)/%.3f)))",
                            text.start(),
                            edge,
                            text.start() + text.duration(),
                            edge);
                }
            }
            for (int i = 0; i < lines.size(); i++) {
                String file = "text-" + (counter++) + ".txt";
                Files.writeString(workDir.resolve(file), lines.get(i), StandardCharsets.UTF_8);
                draws.add(new Draw(
                        file,
                        fontSize,
                        normalizeColor(text.color()),
                        text.start(),
                        text.start() + text.duration(),
                        x + "+(" + boxWidth + "-text_w)/2",
                        String.valueOf(top + i * lineHeight),
                        alpha,
                        0));
                if (draws.size() > MAX_DRAWS) throw error(7);
            }
        }
        return draws;
    }

    private static List<String> wrap(String text, int maxChars) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            double used = 0;
            for (int offset = 0; offset < paragraph.length(); ) {
                int codePoint = paragraph.codePointAt(offset);
                offset += Character.charCount(codePoint);
                double charWidth = codePoint > 0x2E80 ? 1.0 : 0.56;
                if (used + charWidth > maxChars && line.length() > 0) {
                    lines.add(line.toString());
                    line.setLength(0);
                    used = 0;
                }
                line.appendCodePoint(codePoint);
                used += charWidth;
            }
            lines.add(line.toString());
        }
        if (lines.isEmpty()) lines.add("");
        return lines;
    }

    private static String normalizeColor(String value) {
        if (StrUtil.isBlank(value)) return "0xFFFFFF";
        String trimmed = value.trim();
        if (trimmed.startsWith("#")) {
            String hex = trimmed.substring(1);
            if (hex.length() == 3)
                hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2)
                        + hex.charAt(2);
            if (hex.length() == 6 && hex.chars().allMatch(ch -> Character.digit(ch, 16) >= 0))
                return "0x" + hex.toUpperCase(Locale.ROOT);
        }
        if (trimmed.matches("0x[0-9a-fA-F]{6}")) return trimmed;
        if (trimmed.matches("0x[0-9a-fA-F]{8}")) return trimmed;
        return "0xFFFFFF";
    }

    private static void copyFont(Path source, Path target) throws IOException {
        try {
            Files.deleteIfExists(target);
            Files.createLink(target, source);
        } catch (IOException | UnsupportedOperationException linkFailure) {
            Files.copy(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private Validated validate(CanvasSmartEditComposeRequests.Submit request, Workspace workspace) {
        if (request == null
                || request.getProjectId() == null
                || request.getProjectId() <= 0
                || StrUtil.isBlank(request.getNodeId())
                || request.getNodeId().length() > 160
                || StrUtil.isBlank(request.getOperationId())
                || request.getOperationId().length() > 160
                || StrUtil.isBlank(request.getFingerprint())
                || request.getFingerprint().length() > 200_000) throw error(1);
        int width = request.getWidth() == null ? 1280 : request.getWidth();
        int height = request.getHeight() == null ? 720 : request.getHeight();
        double duration = request.getDurationSeconds() == null ? Double.NaN : request.getDurationSeconds();
        if (width < 64
                || width > 3840
                || height < 64
                || height > 3840
                || width % 2 != 0
                || height % 2 != 0
                || !Double.isFinite(duration)
                || duration < 0.05
                || duration > 3600) throw error(6);
        Set<String> hidden = new HashSet<>();
        if (request.getHiddenTracks() != null) {
            for (String track : request.getHiddenTracks()) {
                if (track != null && TRACK_NAMES.contains(track)) hidden.add(track);
            }
        }
        List<Clip> inputClips = request.getClips() == null ? List.of() : request.getClips();
        if (inputClips.size() > MAX_CLIPS) throw error(7);
        List<ClipSpec> clips = new ArrayList<>();
        for (Clip clip : inputClips) {
            if (clip == null) throw error(3);
            if (hidden.contains(clip.getTrack())) continue;
            clips.add(clip(clip, workspace, duration));
        }
        List<SubtitleSpec> subtitles = new ArrayList<>();
        List<Subtitle> inputSubtitles = request.getSubtitles() == null ? List.of() : request.getSubtitles();
        if (inputSubtitles.size() > MAX_TEXTS) throw error(7);
        if (!hidden.contains("subtitle")) {
            for (Subtitle subtitle : inputSubtitles) {
                if (subtitle == null
                        || StrUtil.isBlank(subtitle.getText())
                        || subtitle.getText().length() > 1000) throw error(5);
                checkTiming(subtitle.getTimelineStartSeconds(), subtitle.getDurationSeconds(), duration);
                subtitles.add(new SubtitleSpec(
                        subtitle.getTimelineStartSeconds(), subtitle.getDurationSeconds(), subtitle.getText()));
            }
        }
        List<TextSpec> texts = new ArrayList<>();
        List<TextItem> inputTexts = request.getTexts() == null ? List.of() : request.getTexts();
        if (inputTexts.size() > MAX_TEXTS) throw error(7);
        if (!hidden.contains("text")) {
            for (TextItem item : inputTexts) {
                if (item == null
                        || StrUtil.isBlank(item.getText())
                        || item.getText().length() > 2000) throw error(5);
                checkTiming(item.getTimelineStartSeconds(), item.getDurationSeconds(), duration);
                double fontSize = item.getFontSize() == null ? 48d : item.getFontSize();
                if (!Double.isFinite(fontSize) || fontSize < 4 || fontSize > 500) throw error(5);
                String animation = item.getAnimation() == null ? "none" : item.getAnimation();
                if (!ANIMATIONS.contains(animation)) throw error(5);
                OverlayRect rect = item.getRect() == null ? rect(0.1, 0.25, 0.8, 0.25) : item.getRect();
                checkRect(rect);
                texts.add(new TextSpec(
                        item.getTimelineStartSeconds(),
                        item.getDurationSeconds(),
                        item.getText(),
                        fontSize,
                        item.getColor(),
                        rect,
                        animation));
            }
        }
        if (clips.isEmpty() && subtitles.isEmpty() && texts.isEmpty()) throw error(7);
        return new Validated(request, clips, subtitles, texts, duration, width, height);
    }

    private ClipSpec clip(Clip clip, Workspace workspace, double duration) {
        if (StrUtil.isBlank(clip.getClipId())
                || clip.getClipId().length() > 160
                || clip.getTrack() == null
                || !TRACKS.contains(clip.getTrack())
                || clip.getSourceResourceId() == null
                || clip.getSourceResourceId() <= 0
                || clip.getTimelineStartSeconds() == null
                || clip.getRangeStartSeconds() == null
                || clip.getRangeEndSeconds() == null) throw error(3);
        double timelineStart = clip.getTimelineStartSeconds();
        double rangeStart = clip.getRangeStartSeconds();
        double rangeEnd = clip.getRangeEndSeconds();
        if (!Double.isFinite(timelineStart)
                || !Double.isFinite(rangeStart)
                || !Double.isFinite(rangeEnd)
                || timelineStart < 0
                || rangeStart < 0
                || rangeEnd - rangeStart < MIN_CLIP_SECONDS
                || timelineStart + (rangeEnd - rangeStart) > duration + DURATION_TOLERANCE) throw error(3);
        double volume = clip.getVolume() == null ? 1d : clip.getVolume();
        if (!Double.isFinite(volume) || volume < 0 || volume > 4) throw error(3);
        OverlayRect rect = "overlay".equals(clip.getTrack())
                ? (clip.getOverlayRect() == null ? rect(0.62, 0.08, 0.32, 0.32) : clip.getOverlayRect())
                : rect(0, 0, 1, 1);
        if ("overlay".equals(clip.getTrack())) checkRect(rect);
        Transition transition = clip.getTransitionOut();
        if (transition != null) {
            String type = transition.getType() == null ? "cut" : transition.getType();
            double value = transition.getDurationSeconds() == null ? 0 : transition.getDurationSeconds();
            if (!TRANSITIONS.contains(type) || !Double.isFinite(value) || value < 0 || value > 30) throw error(3);
            if ("cut".equals(type) || value <= 0) transition = null;
        }
        List<Long> ids = List.of(clip.getSourceResourceId());
        List<CanvasResource> resources = canvasMapper.selectCanvasResources(workspace.getId(), ids);
        CanvasResource resource = resources == null || resources.isEmpty() ? null : resources.get(0);
        String expectedType = "audio".equals(clip.getTrack()) ? "AUDIO" : "VIDEO";
        if (resource == null
                || !Objects.equals(resource.getWorkspaceId(), workspace.getId())
                || StrUtil.isBlank(resource.getStorageUrl())
                || !expectedType.equalsIgnoreCase(resource.getMediaType())
                || (resource.getStatus() != null && !"ACTIVE".equalsIgnoreCase(resource.getStatus()))) {
            throw error(4);
        }
        return new ClipSpec(
                clip.getClipId(),
                clip.getTrack(),
                resource,
                clip.getSourceResourceId(),
                timelineStart,
                rangeStart,
                rangeEnd,
                volume,
                rect,
                transition);
    }

    private static void checkTiming(Double start, Double durationValue, double total) {
        if (start == null
                || durationValue == null
                || !Double.isFinite(start)
                || !Double.isFinite(durationValue)
                || start < 0
                || durationValue <= 0
                || start + durationValue > total + DURATION_TOLERANCE) throw error(5);
    }

    private static void checkRect(OverlayRect rect) {
        if (rect == null
                || rect.getX() == null
                || rect.getY() == null
                || rect.getW() == null
                || rect.getH() == null
                || !Double.isFinite(rect.getX())
                || !Double.isFinite(rect.getY())
                || !Double.isFinite(rect.getW())
                || !Double.isFinite(rect.getH())
                || rect.getX() < 0
                || rect.getY() < 0
                || rect.getW() <= 0
                || rect.getH() <= 0
                || rect.getX() + rect.getW() > 1.01
                || rect.getY() + rect.getH() > 1.01) throw error(5);
    }

    private static OverlayRect rect(double x, double y, double w, double h) {
        OverlayRect rect = new OverlayRect();
        rect.setX(x);
        rect.setY(y);
        rect.setW(w);
        rect.setH(h);
        return rect;
    }

    private Workspace workspaceOrThrow(Long projectId) {
        Workspace workspace = canvasMapper.selectWorkspaceByProject(projectId);
        if (workspace == null) throw error(2);
        return workspace;
    }

    private JSONObject requireSameScope(JSONObject job, CanvasSmartEditComposeRequests.Submit request, Long userId) {
        if (!Objects.equals(job.getLong("userId"), userId)
                || !String.valueOf(request.getProjectId()).equals(job.getString("projectId"))
                || !Objects.equals(job.getString("nodeId"), request.getNodeId())) throw error(8);
        return job;
    }

    private static boolean active(String status) {
        return "queued".equals(status) || "running".equals(status);
    }

    private Object guard(String jobId) {
        return guards.computeIfAbsent(jobId, key -> new Object());
    }

    private JSONObject loadJob(String jobId) {
        try {
            String raw = redissonClient.<String>getBucket(jobKey(jobId)).get();
            return raw == null ? null : JSON.parseObject(raw);
        } catch (RuntimeException error) {
            return null;
        }
    }

    private void saveJob(JSONObject job) {
        String jobId = job.getString("jobId");
        RBucket<String> bucket = redissonClient.getBucket(jobKey(jobId));
        bucket.set(JSON.toJSONString(job));
        bucket.expire(JOB_TTL);
    }

    private static String jobKey(String jobId) {
        return KEY_PREFIX + "job:" + jobId;
    }

    private boolean activeProgress(String jobId, int progress) {
        synchronized (guard(jobId)) {
            JSONObject job = loadJob(jobId);
            if (job == null || !active(job.getString("status"))) return false;
            job.put("status", "running");
            job.put("progress", progress);
            saveJob(job);
            return true;
        }
    }

    private void finishJob(String jobId, boolean success, String resourceId, String resourceUrl, String errorMessage) {
        synchronized (guard(jobId)) {
            JSONObject job = loadJob(jobId);
            if (job == null || "cancelled".equals(job.getString("status"))) return;
            job.put("status", success ? "succeeded" : "failed");
            job.put("progress", success ? 100 : Math.min(95, job.getIntValue("progress")));
            if (resourceId != null) job.put("resourceId", resourceId);
            if (resourceUrl != null) job.put("resourceUrl", resourceUrl);
            if (errorMessage != null) job.put("errorMessage", errorMessage);
            saveJob(job);
        }
    }

    private boolean isCancelled(String jobId) {
        JSONObject job = loadJob(jobId);
        return job == null || "cancelled".equals(job.getString("status"));
    }

    private Map<String, Object> submitResponse(JSONObject job) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("jobId", job.getString("jobId"));
        result.put("status", job.getString("status"));
        return result;
    }

    private Map<String, Object> jobView(JSONObject job) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("jobId", job.getString("jobId"));
        view.put("projectId", job.getString("projectId"));
        view.put("nodeId", job.getString("nodeId"));
        view.put("status", job.getString("status"));
        view.put("progress", job.getIntValue("progress"));
        view.put("fingerprint", job.getString("fingerprint"));
        if (job.get("resourceId") != null) view.put("resourceId", job.getString("resourceId"));
        if (job.get("resourceUrl") != null) view.put("resourceUrl", job.getString("resourceUrl"));
        if (job.get("errorMessage") != null) view.put("errorMessage", job.getString("errorMessage"));
        return view;
    }

    private static long sourceId(Long workspaceId, Long userId, String jobId, int index) {
        return Long.parseUnsignedLong(
                        sha256(workspaceId + ":" + userId + ":" + jobId + ":" + index)
                                .substring(0, 15),
                        16)
                + 1;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private static int round(double value) {
        return (int) Math.round(value);
    }

    private static String seconds(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static ServiceException error(int code) {
        return new ServiceException(Messages.get(
                "error.application_core.canvas.service.impl.canvas_smart_edit_compose_service_impl." + code));
    }

    private static void deleteRecursively(Path directory) {
        if (directory == null) return;
        try (var paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best-effort cleanup of per-job temporary files.
                }
            });
        } catch (IOException ignored) {
            // Best-effort cleanup of per-job temporary files.
        }
    }

    private record ClipSpec(
            String clipId,
            String track,
            CanvasResource resource,
            long resourceId,
            double timelineStart,
            double rangeStart,
            double rangeEnd,
            double volume,
            OverlayRect overlayRect,
            Transition transition) {
        double duration() {
            return rangeEnd - rangeStart;
        }
    }

    private record SubtitleSpec(double start, double duration, String text) {}

    private record TextSpec(
            double start,
            double duration,
            String text,
            double fontSize,
            String color,
            OverlayRect rect,
            String animation) {}

    private record Validated(
            CanvasSmartEditComposeRequests.Submit request,
            List<ClipSpec> clips,
            List<SubtitleSpec> subtitles,
            List<TextSpec> texts,
            double duration,
            int width,
            int height) {}

    private record Draw(
            String textFile,
            int fontSize,
            String color,
            double start,
            double end,
            String xExpr,
            String yExpr,
            String alphaExpr,
            int border) {}

    private record VideoFile(String name, byte[] bytes) implements MultipartFile {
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
            return "video/mp4";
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
