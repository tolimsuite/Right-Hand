package cn.tolim.righthand.consumer.previz.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.previz.service.PrevizArtifactService;
import cn.tolim.righthand.application.core.previz.service.PrevizModelService;
import cn.tolim.righthand.application.core.previz.service.PrevizProjectService;
import cn.tolim.righthand.application.core.previz.workspace.PrevizSourceStore;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(API_PATH + "/user/previz")
@Tag(name = "Standalone 3D project")
@ConditionalOnProperty(prefix = "right-hand.previz", name = "enabled", havingValue = "true")
public class PrevizProjectController {
    private final PrevizProjectService projects;
    private final PrevizSourceStore sources;
    private final PrevizModelService models;
    private final PrevizArtifactService artifacts;
    private final cn.tolim.righthand.application.core.previz.service.PrevizReferenceImageStore referenceImages;
    private final cn.tolim.righthand.application.core.previz.service.PrevizEditorStore editors;
    private final org.springframework.beans.factory.ObjectProvider<
                    cn.tolim.righthand.application.core.previz.service.PrevizPreviewService>
            previews;

    @Data
    public static class PreviewRequest {
        @NotBlank
        @Size(max = 100)
        private String projectId;

        @jakarta.validation.constraints.NotNull
        @jakarta.validation.constraints.Positive
        private Long stepId;

        @jakarta.validation.constraints.NotNull
        private com.alibaba.fastjson2.JSONObject options;
    }

    @PostMapping("/build/preview")
    public AjaxResult preview(@Valid @RequestBody PreviewRequest request) throws IOException, InterruptedException {
        var service = previews.getIfAvailable();
        if (service == null)
            throw new ServiceException(Messages.get("error.consumer.previz.controller.previz_project_controller.1"));
        return AjaxResult.success(service.preview(
                SecurityUtils.getUserId(), request.getProjectId(), request.getStepId(), request.getOptions()));
    }

    @PostMapping("/reference-image/read")
    public AjaxResult referenceImage(@Valid @RequestBody SourceReadRequest request) throws IOException {
        var image = referenceImages.read(SecurityUtils.getUserId(), request.getProjectId(), request.getVersion());
        return AjaxResult.success(Map.of(
                "contentBase64",
                java.util.Base64.getEncoder().encodeToString(image.bytes()),
                "mimeType",
                image.mimeType(),
                "sha256",
                image.id()));
    }

    @PostMapping("/preview/result")
    public AjaxResult previewResult(@Valid @RequestBody ArtifactRequest request) {
        return AjaxResult.success(
                artifacts.previewReceipt(SecurityUtils.getUserId(), request.getProjectId(), request.getStepId()));
    }

    @Data
    public static class EditorSaveRequest {
        @NotBlank
        @Size(max = 100)
        private String projectId;

        @Size(max = 64)
        private String expectedVersion;

        @jakarta.validation.constraints.NotNull
        private com.alibaba.fastjson2.JSONObject state;
    }

    @PostMapping("/editor/current")
    public AjaxResult editorCurrent(@Valid @RequestBody ProjectRequest request) throws IOException {
        var result = new LinkedHashMap<String, Object>();
        result.put("editorVersion", editors.current(SecurityUtils.getUserId(), request.getProjectId()));
        return AjaxResult.success(result);
    }

    @PostMapping("/editor/read")
    public AjaxResult editorRead(@Valid @RequestBody SourceReadRequest request) throws IOException {
        return AjaxResult.success(
                editors.read(SecurityUtils.getUserId(), request.getProjectId(), request.getVersion()));
    }

    @PostMapping("/editor/save")
    public AjaxResult editorSave(@Valid @RequestBody EditorSaveRequest request) throws IOException {
        try {
            return AjaxResult.success(Map.of(
                    "editorVersion",
                    editors.save(
                            SecurityUtils.getUserId(),
                            request.getProjectId(),
                            request.getExpectedVersion(),
                            request.getState())));
        } catch (IOException conflict) {
            if (conflict.getMessage() != null && conflict.getMessage().startsWith("SOURCE_VERSION_CONFLICT:"))
                throw new ServiceException(
                        Messages.get("error.consumer.previz.controller.previz_project_controller.2"), 409);
            throw conflict;
        }
    }

    @Data
    public static class ImageSaveRequest {
        @NotBlank
        @Size(max = 100)
        private String projectId;

        @NotBlank
        @Size(max = 6990508)
        private String contentBase64;
    }

    @PostMapping("/reference-image/save")
    @Operation(
            summary = "Saves a standalone project reference image",
            description =
                    "Saves an immutable image after validating project permissions and image content; returns the content fingerprint, not the disk path")
    public AjaxResult saveReferenceImage(@Valid @RequestBody ImageSaveRequest request) {
        try {
            var image =
                    referenceImages.save(SecurityUtils.getUserId(), request.getProjectId(), request.getContentBase64());
            return AjaxResult.success(Map.of(
                    "objectId",
                    image.id(),
                    "contentHash",
                    image.id(),
                    "mimeType",
                    image.mimeType(),
                    "width",
                    image.width(),
                    "height",
                    image.height(),
                    "sizeBytes",
                    image.bytes().length));
        } catch (IOException invalid) {
            throw new ServiceException(Messages.get("error.consumer.previz.controller.previz_project_controller.3"));
        }
    }

    @Data
    public static class ArtifactRequest {
        @NotBlank
        @Size(max = 100)
        private String projectId;

        @jakarta.validation.constraints.NotNull
        @jakarta.validation.constraints.Positive
        private Long stepId;
    }

    @PostMapping("/build/artifact")
    @Operation(
            summary = "Read confirmed build artifacts",
            description =
                    "Verifies project permissions, the original task receipt, and the file fingerprint; does not accept server paths supplied by the model")
    public AjaxResult artifact(@Valid @RequestBody ArtifactRequest request) {
        try {
            return AjaxResult.success(
                    artifacts.read(SecurityUtils.getUserId(), request.getProjectId(), request.getStepId()));
        } catch (IOException unavailable) {
            throw new ServiceException(Messages.get("error.consumer.previz.controller.previz_project_controller.4"));
        }
    }

    @PostMapping("/build/native-file")
    @Operation(
            summary = "Downloads an archived Blender project",
            description =
                    "Verifies project permission, successful steps, file size, and original archive fingerprint, then streams the native project")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.InputStreamResource> nativeFile(
            @Valid @RequestBody ArtifactRequest request) throws IOException {
        var file = artifacts.nativeFile(SecurityUtils.getUserId(), request.getProjectId(), request.getStepId());
        var input = java.nio.file.Files.newInputStream(file.path(), java.nio.file.LinkOption.NOFOLLOW_LINKS);
        return org.springframework.http.ResponseEntity.ok()
                .header("Cache-Control", "private, no-store")
                .header("Content-Disposition", "attachment; filename=scene.blend")
                .header("X-Content-SHA256", file.sha256())
                .contentLength(file.sizeBytes())
                .contentType(org.springframework.http.MediaType.APPLICATION_OCTET_STREAM)
                .body(new org.springframework.core.io.InputStreamResource(input));
    }

    @PostMapping("/build/manifest")
    @Operation(
            summary = "Reads the archived build manifest",
            description =
                    "Returns only metadata for successful steps accessible to the current project, without reading large file contents")
    public AjaxResult buildManifest(@Valid @RequestBody ArtifactRequest request) {
        return AjaxResult.success(
                artifacts.manifest(SecurityUtils.getUserId(), request.getProjectId(), request.getStepId()));
    }

    @Data
    public static class CreateRequest {
        @NotBlank
        @Size(max = 120)
        private String title;

        @NotBlank
        @Size(max = 100)
        private String clientRequestId;
    }

    @Data
    public static class ProjectRequest {
        @NotBlank
        @Size(max = 100)
        private String projectId;
    }

    @Data
    public static class SourceSaveRequest {
        @NotBlank
        @Size(max = 100)
        private String projectId;

        private String expectedVersion;

        @NotEmpty
        @Size(max = 125)
        private Map<String, String> files;
    }

    @Data
    public static class SourceReadRequest {
        @NotBlank
        @Size(max = 100)
        private String projectId;

        @NotBlank
        @Size(min = 64, max = 64)
        private String version;
    }

    @PostMapping("/project/create")
    @Operation(
            summary = "Creates an independent 3D project",
            description = "The current signed-in user is the owner; does not create a free-form canvas workspace")
    public AjaxResult create(@Valid @RequestBody CreateRequest request) {
        return AjaxResult.success(
                projects.create(SecurityUtils.getUserId(), request.getTitle(), request.getClientRequestId()));
    }

    @PostMapping("/project/detail")
    @Operation(
            summary = "Reads a standalone 3D project",
            description = "Validates current project member permission, then returns project metadata")
    public AjaxResult detail(@Valid @RequestBody ProjectRequest request) {
        return AjaxResult.success(projects.detail(SecurityUtils.getUserId(), request.getProjectId()));
    }

    @PostMapping("/model/catalog")
    @Operation(
            summary = "Read available text models for creating a 3D project",
            description =
                    "Reuses model readiness validation for the fixed Agent version; read-only, does not create projects or invoke models")
    public AjaxResult modelCatalog() {
        return AjaxResult.success(models.catalog(SecurityUtils.getUserId()));
    }

    @PostMapping("/model/options")
    @Operation(
            summary = "Reads project text model options",
            description =
                    "Reuses validation of the current space's fixed Agent version and model protocol; does not return provider credentials")
    public AjaxResult models(@Valid @RequestBody ProjectRequest request) {
        return AjaxResult.success(models.options(SecurityUtils.getUserId(), request.getProjectId()));
    }

    @PostMapping("/source/save")
    @Operation(
            summary = "Save source code version",
            description =
                    "Uses the expected version for concurrency validation; writes UTF-8 source code to private disk storage without storing file contents in the database")
    public AjaxResult save(@Valid @RequestBody SourceSaveRequest request) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        request.getFiles().forEach((name, content) -> {
            if (content == null)
                throw new ServiceException(
                        Messages.get("error.consumer.previz.controller.previz_project_controller.5"));
            files.put(name, content.getBytes(StandardCharsets.UTF_8));
        });
        try {
            String version = sources.save(
                    SecurityUtils.getUserId(), request.getProjectId(), request.getExpectedVersion(), files);
            return AjaxResult.success(Map.of("sourceVersionId", version));
        } catch (IOException | IllegalArgumentException exception) {
            log.error(
                    Messages.get("log.consumer.previz.controller.previz_project_controller.1", request.getProjectId()),
                    exception);
            if (exception instanceof PrevizSourceStore.SourceQuotaExceededException)
                throw new ServiceException(
                        Messages.get("error.consumer.previz.controller.previz_project_controller.6"), 429);
            if (exception.getMessage() != null && exception.getMessage().startsWith("SOURCE_VERSION_CONFLICT:"))
                throw new ServiceException(
                        Messages.get("error.consumer.previz.controller.previz_project_controller.7"), 409);
            throw new ServiceException(Messages.get("error.consumer.previz.controller.previz_project_controller.8"));
        }
    }

    @PostMapping("/source/read")
    @Operation(
            summary = "Reads the pinned source code version",
            description =
                    "Validates project permission and content fingerprint, then returns the text file without returning the server path")
    public AjaxResult read(@Valid @RequestBody SourceReadRequest request) {
        try {
            Map<String, String> files = new LinkedHashMap<>();
            sources.read(SecurityUtils.getUserId(), request.getProjectId(), request.getVersion())
                    .forEach((name, content) -> files.put(name, new String(content, StandardCharsets.UTF_8)));
            return AjaxResult.success(Map.of("sourceVersionId", request.getVersion(), "files", files));
        } catch (IOException | IllegalArgumentException exception) {
            log.error(
                    Messages.get("log.consumer.previz.controller.previz_project_controller.2", request.getProjectId()),
                    exception);
            throw new ServiceException(Messages.get("error.consumer.previz.controller.previz_project_controller.9"));
        }
    }

    @PostMapping("/source/current")
    @Operation(
            summary = "Read the current source code version",
            description =
                    "Validates project permission; sourceVersionId is null when source code has not been saved yet")
    public AjaxResult current(@Valid @RequestBody ProjectRequest request) {
        try {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("sourceVersionId", sources.currentVersion(SecurityUtils.getUserId(), request.getProjectId()));
            return AjaxResult.success(result);
        } catch (IOException | IllegalArgumentException exception) {
            log.error(
                    Messages.get("log.consumer.previz.controller.previz_project_controller.3", request.getProjectId()),
                    exception);
            throw new ServiceException(Messages.get("error.consumer.previz.controller.previz_project_controller.10"));
        }
    }
}
