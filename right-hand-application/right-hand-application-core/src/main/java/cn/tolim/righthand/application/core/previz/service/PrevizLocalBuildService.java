package cn.tolim.righthand.application.core.previz.service;

import cn.tolim.righthand.application.core.previz.workspace.PrevizSourceStore;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "right-hand.previz.local-worker", name = "enabled", havingValue = "true")
public class PrevizLocalBuildService {
    private final PrevizProjectService projects;
    private final PrevizSourceStore sources;
    private final Path node;
    private final Path entry;
    private final Path profile;
    private final Path requests;
    private final PrevizComputeDispatchService dispatch;

    public record NativeFile(Path path, long sizeBytes, String sha256) {}

    public NativeFile nativeArtifact(Long actorId, String projectId, String jobId) throws IOException {
        projects.requireRead(actorId, projectId);
        if (jobId == null || !jobId.matches("[A-Za-z0-9_-]{1,100}"))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.1"));
        JSONObject request = readJson(requests.resolve(jobId + ".json"), 32768);
        JSONObject event = lookupReceipt(
                actorId,
                jobId,
                projectId,
                request.getString("sceneId"),
                request.getString("sourceVersionId"),
                request.getString("engine"));
        if (event == null
                || !"result".equals(event.getString("type"))
                || !"blender".equals(request.getString("engine")))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.2"));
        var files = event.getJSONObject("result").getJSONArray("nativeArtifacts");
        if (files == null
                || files.size() != 1
                || !"scene.blend".equals(files.getJSONObject(0).getString("name")))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.3"));
        JSONObject metadata = files.getJSONObject(0);
        Path root = Path.of(readJson(profile, 16384).getString("executionRoot")).toRealPath();
        Path directory = Path.of(event.getString("outputDirectory"));
        Path file = directory.resolve("scene.blend");
        if (Files.isSymbolicLink(directory)
                || Files.isSymbolicLink(file)
                || !Files.isRegularFile(file)
                || !file.toRealPath().startsWith(root))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.4"));
        long size = Files.size(file);
        if (size < 1 || size > 128L * 1024 * 1024 || size != metadata.getLongValue("sizeBytes"))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.5"));
        String digest;
        try (var input = Files.newInputStream(file)) {
            digest = cn.hutool.crypto.SecureUtil.sha256(input);
        }
        if (!digest.equals(metadata.getString("sha256")))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.6"));
        projects.requireRead(actorId, projectId);
        return new NativeFile(file, size, digest);
    }

    public JSONObject lookupReceipt(
            Long actorId, String jobId, String projectId, String sceneId, String sourceVersion, String engine)
            throws IOException {
        projects.requireRead(actorId, projectId);
        if (jobId == null || !jobId.matches("[A-Za-z0-9_-]{1,100}"))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.7"));
        Path requestFile = requests.resolve(jobId + ".json");
        if (!Files.exists(requestFile)) return null;
        JSONObject request = readJson(requestFile, 32768);
        if (!java.util.Objects.equals(projectId, request.getString("projectId"))
                || !java.util.Objects.equals(sceneId, request.getString("sceneId"))
                || !java.util.Objects.equals(sourceVersion, request.getString("sourceVersionId"))
                || !java.util.Objects.equals(engine, request.getString("engine")))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.8"));
        try (var route = dispatch.route(jobId, projectId, engine, "build", null, false)) {
            if (route.waiting()) return queued(route);
            if (route.managed() && dispatch.binding(jobId).getWorkerJobId() == null) return queued(route);
            JSONObject config = readJson(route.profile(), 16384);
            Path executionRoot = Path.of(config.getString("executionRoot"));
            if (!executionRoot.isAbsolute())
                throw new ServiceException(
                        Messages.get("error.application_core.previz.service.previz_local_build_service.9"));
            Path receipt = executionRoot.resolve(".receipts").resolve(jobId).resolve("result.json");
            if (!Files.exists(receipt) && "REMOTE_COMPUTE".equals(config.getString("mode"))) {
                Path lookupLog = Files.createTempFile(requests, jobId + "-lookup-", ".log");
                ProcessBuilder lookup = new ProcessBuilder(
                        node.toString(),
                        route.managed() ? entry.resolveSibling("remote-cli.mjs").toString() : entry.toString(),
                        route.profile().toString(),
                        requestFile.toString(),
                        "--lookup-only");
                lookup.directory(requests.toFile());
                prepareEnvironment(lookup);
                lookup.redirectErrorStream(true).redirectOutput(lookupLog.toFile());
                Process process = lookup.start();
                try {
                    if (!process.waitFor(35, TimeUnit.SECONDS)) stop(process);
                } catch (InterruptedException interrupted) {
                    stop(process);
                    Thread.currentThread().interrupt();
                }
            }
            if (!Files.exists(receipt)) {
                dispatch.reconcile(route);
                JSONObject pending = new JSONObject();
                pending.put("type", "error");
                pending.put("state", "UNKNOWN");
                pending.put("code", "WORKER_RECEIPT_PENDING");
                return pending;
            }
            JSONObject event = readJson(receipt, 1024 * 1024).getJSONObject("event");
            if (event == null)
                throw new ServiceException(
                        Messages.get("error.application_core.previz.service.previz_local_build_service.10"));
            if ("result".equals(event.getString("type"))) {
                JSONObject result = event.getJSONObject("result");
                if (result == null
                        || !jobId.equals(result.getString("jobId"))
                        || !java.util.Objects.equals(projectId, result.getString("projectId"))
                        || !java.util.Objects.equals(sceneId, result.getString("sceneId"))
                        || !java.util.Objects.equals(sourceVersion, result.getString("sourceSha256"))
                        || !java.util.Objects.equals(engine, result.getString("engine")))
                    throw new ServiceException(
                            Messages.get("error.application_core.previz.service.previz_local_build_service.11"));
            }
            dispatch.reconcile(route);
            return event;
        }
    }

    private static JSONObject readJson(Path file, long limit) throws IOException {
        if (Files.isSymbolicLink(file) || !Files.isRegularFile(file) || Files.size(file) > limit)
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.12"));
        try {
            return JSON.parseObject(Files.readString(file, StandardCharsets.UTF_8));
        } catch (RuntimeException invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.13"));
        }
    }

    public JSONObject artifact(Long actorId, String projectId, String jobId) throws IOException {
        projects.requireRead(actorId, projectId);
        if (jobId == null || !jobId.matches("[A-Za-z0-9_-]{1,100}"))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.1"));
        JSONObject request = readJson(requests.resolve(jobId + ".json"), 32768);
        JSONObject event = lookupReceipt(
                actorId,
                jobId,
                projectId,
                request.getString("sceneId"),
                request.getString("sourceVersionId"),
                request.getString("engine"));
        if (event == null || !"result".equals(event.getString("type")))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.14"));
        Path root = Path.of(readJson(profile, 16384).getString("executionRoot")).toRealPath();
        Path directory = Path.of(event.getString("outputDirectory"));
        if (Files.isSymbolicLink(directory) || !directory.toRealPath().startsWith(root))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.15"));
        Path file = directory.resolve("scene.glb");
        if (Files.isSymbolicLink(file)
                || !Files.isRegularFile(file)
                || !file.toRealPath().startsWith(root)
                || Files.size(file) > 32L * 1024 * 1024)
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.16"));
        byte[] data = Files.readAllBytes(file);
        JSONObject result = event.getJSONObject("result");
        String digest = cn.hutool.crypto.SecureUtil.sha256(new java.io.ByteArrayInputStream(data));
        if (result.getJSONObject("artifact") == null
                || !digest.equals(result.getJSONObject("artifact").getString("sha256")))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.17"));
        projects.requireRead(actorId, projectId);
        JSONObject response = JSON.parseObject(result.toJSONString());
        response.put("contentBase64", java.util.Base64.getEncoder().encodeToString(data));
        response.put("mimeType", "model/gltf-binary");
        return response;
    }

    public PrevizLocalBuildService(
            PrevizProjectService projects,
            PrevizSourceStore sources,
            @Value("${right-hand.previz.local-worker.node}") String node,
            @Value("${right-hand.previz.local-worker.entry}") String entry,
            @Value("${right-hand.previz.local-worker.profile}") String profile,
            @Value("${right-hand.previz.local-worker.requests-root}") String requests,
            PrevizComputeDispatchService dispatch)
            throws IOException {
        this.projects = projects;
        this.sources = sources;
        this.dispatch = dispatch;
        this.node = existingFile(node);
        this.entry = existingFile(entry);
        this.profile = existingFile(profile);
        Path requestRoot = Path.of(requests);
        if (!requestRoot.isAbsolute())
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.18"));
        Files.createDirectories(requestRoot);
        if (Files.isSymbolicLink(requestRoot))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.19"));
        this.requests = requestRoot.toRealPath();
    }

    public JSONObject execute(
            Long actorId,
            String jobId,
            String projectId,
            String sceneId,
            String sourceVersion,
            String engine,
            String engineOrigin,
            String sourceEntry,
            boolean keepBlend)
            throws IOException, InterruptedException {
        projects.requireWrite(actorId, projectId);
        if (jobId == null
                || !jobId.matches("[A-Za-z0-9_-]{1,100}")
                || sceneId == null
                || !sceneId.matches("[A-Za-z0-9_-]{1,100}"))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.20"));
        if (!"threejs".equals(engine) && !"blender".equals(engine))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.21"));
        if (!java.util.Set.of("user", "project", "default", "plan").contains(engineOrigin == null ? "" : engineOrigin))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.22"));
        Map<String, byte[]> snapshot = sources.read(actorId, projectId, sourceVersion);
        if (!snapshot.containsKey(sourceEntry))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.23"));
        JSONObject request = new JSONObject();
        request.put("protocol", "right-hand.scene-build/1");
        request.put("jobId", jobId);
        request.put("projectId", projectId);
        request.put("sceneId", sceneId);
        request.put("sourceVersionId", sourceVersion);
        request.put("sourceSha256", sourceVersion);
        request.put("engine", engine);
        request.put("entry", sourceEntry);
        request.put("engineSelection", Map.of("origin", engineOrigin));
        request.put("keepBlend", keepBlend);
        Path requestFile = requests.resolve(jobId + ".json");
        byte[] bytes = JSON.toJSONBytes(request);
        try {
            Files.write(requestFile, bytes, StandardOpenOption.CREATE_NEW);
        } catch (java.nio.file.FileAlreadyExistsException existing) {
            if (Files.isSymbolicLink(requestFile) || !java.util.Arrays.equals(bytes, Files.readAllBytes(requestFile)))
                throw new ServiceException(
                        Messages.get("error.application_core.previz.service.previz_local_build_service.24"));
        }
        try (var route = dispatch.route(jobId, projectId, engine, "build", null, true)) {
            if (route.waiting()) return queued(route);
            Path output = Files.createTempFile(requests, jobId + "-", ".log");
            ProcessBuilder builder = new ProcessBuilder(
                    node.toString(),
                    route.managed() ? entry.resolveSibling("remote-cli.mjs").toString() : entry.toString(),
                    route.profile().toString(),
                    requestFile.toString());
            builder.directory(requests.toFile());
            prepareEnvironment(builder);
            builder.redirectErrorStream(true).redirectOutput(output.toFile());
            dispatch.beforeSubmission(route);
            Process process = builder.start();
            try {
                if (!process.waitFor(150, TimeUnit.SECONDS)) {
                    stop(process);
                    throw new ServiceException(
                            Messages.get("error.application_core.previz.service.previz_local_build_service.25"));
                }
            } catch (InterruptedException interrupted) {
                stop(process);
                Thread.currentThread().interrupt();
                throw interrupted;
            }
            if (Files.size(output) > 1024 * 1024)
                throw new ServiceException(
                        Messages.get("error.application_core.previz.service.previz_local_build_service.26"));
            String text = Files.readString(output, StandardCharsets.UTF_8).strip();
            String last = text.substring(text.lastIndexOf('\n') + 1);
            JSONObject event;
            try {
                event = JSON.parseObject(last);
            } catch (RuntimeException invalid) {
                throw new ServiceException(
                        Messages.get("error.application_core.previz.service.previz_local_build_service.27"));
            }
            if (event == null)
                throw new ServiceException(
                        Messages.get("error.application_core.previz.service.previz_local_build_service.28"));
            if ("result".equals(event.getString("type"))) {
                JSONObject result = event.getJSONObject("result");
                if (process.exitValue() != 0
                        || result == null
                        || !jobId.equals(result.getString("jobId"))
                        || !projectId.equals(result.getString("projectId"))
                        || !sceneId.equals(result.getString("sceneId"))
                        || !sourceVersion.equals(result.getString("sourceSha256"))
                        || !engine.equals(result.getString("engine")))
                    throw new ServiceException(
                            Messages.get("error.application_core.previz.service.previz_local_build_service.29"));
            }
            projects.requireWrite(actorId, projectId);
            dispatch.reconcile(route);
            return event;
        }
    }

    private static JSONObject queued(PrevizComputeDispatchService.Route route) {
        return JSONObject.of(
                "type",
                "deferred",
                "state",
                "QUEUED",
                "code",
                "COMPUTE_CAPACITY_WAIT",
                "queuePosition",
                route.queuePosition(),
                "message",
                route.waitingMessage());
    }

    public void cancelQueued(Long actor, String job, String project) throws IOException {
        if (actor == null || actor <= 0)
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.30"), 409);
        cn.tolim.righthand.application.core.compute.ComputeResourcePolicy.key(job);
        Path file = requests.resolve(job + ".json");
        if (Files.exists(file) && !project.equals(readJson(file, 32768).getString("projectId")))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.31"), 409);
        dispatch.cancelUnsubmitted(job, project);
    }

    private static Path existingFile(String value) throws IOException {
        Path file = Path.of(value);
        if (!file.isAbsolute() || Files.isSymbolicLink(file) || !Files.isRegularFile(file))
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.previz.service.previz_local_build_service.32"));
        return file.toRealPath();
    }

    private void prepareEnvironment(ProcessBuilder builder) {
        Map<String, String> environment = builder.environment();
        environment
                .keySet()
                .removeIf(key -> !java.util.Set.of("PATH", "SYSTEMROOT", "WINDIR", "PATHEXT", "COMSPEC")
                        .contains(key.toUpperCase(java.util.Locale.ROOT)));
        environment.put("TEMP", requests.toString());
        environment.put("TMP", requests.toString());
    }

    private static void stop(Process process) {
        process.descendants().forEach(child -> child.destroyForcibly());
        process.destroyForcibly();
    }
}
