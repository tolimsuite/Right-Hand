package com.righthand.apps.endpoint.compute;

import com.righthand.compute.domain.ComputeNodeHealthStatus;
import com.righthand.compute.service.node.ComputeNodeCertificateInspector;
import com.righthand.compute.service.node.ComputeNodeCertificateView;
import com.righthand.compute.service.node.ComputeNodeHealthRecordView;
import com.righthand.compute.service.node.ComputeNodeProbeService;
import com.righthand.compute.service.node.ComputeNodeProbeView;
import com.righthand.compute.service.node.ComputeNodeService;
import com.righthand.compute.service.node.ComputeNodeView;
import com.righthand.compute.service.node.RecordComputeNodeProbeCommand;
import com.righthand.compute.service.node.SaveComputeNodeCommand;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/compute")
public class ComputeNodeController {
    private final ComputeNodeService computeNodeService;
    private final ComputeNodeProbeService computeNodeProbeService;
    private final ComputeNodeCertificateInspector certificateInspector;
    private final IdentityService identityService;

    public ComputeNodeController(
            ComputeNodeService computeNodeService,
            ComputeNodeProbeService computeNodeProbeService,
            ComputeNodeCertificateInspector certificateInspector,
            IdentityService identityService) {
        this.computeNodeService = computeNodeService;
        this.computeNodeProbeService = computeNodeProbeService;
        this.certificateInspector = certificateInspector;
        this.identityService = identityService;
    }

    @PostMapping("/nodes")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ResponseEntity<ComputeNodeView> createNode(@Valid @RequestBody SaveNodeRequest request) {
        ComputeNodeView view = computeNodeService.create(toCommand(request), actorUserId());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{nodeId}")
                .buildAndExpand(view.id())
                .toUri();
        return ResponseEntity.created(location).body(view);
    }

    @GetMapping("/nodes")
    @PreAuthorize("hasAuthority('compute:read')")
    public PageResponse<ComputeNodeView> listNodes(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String poolCode,
            @RequestParam(required = false) String healthStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                computeNodeService.list(keyword, state, poolCode, healthStatus, page, size),
                view -> view);
    }

    @GetMapping("/nodes/{nodeId}")
    @PreAuthorize("hasAuthority('compute:read')")
    public ComputeNodeView getNode(@PathVariable long nodeId) {
        return computeNodeService.get(nodeId);
    }

    @PutMapping("/nodes/{nodeId}")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ComputeNodeView updateNode(
            @PathVariable long nodeId, @Valid @RequestBody SaveNodeRequest request) {
        return computeNodeService.update(nodeId, toCommand(request), actorUserId());
    }

    @PostMapping("/nodes/{nodeId}/activate")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ComputeNodeView activateNode(@PathVariable long nodeId) {
        return computeNodeService.activate(nodeId, actorUserId());
    }

    @PostMapping("/nodes/{nodeId}/maintenance")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ComputeNodeView changeMaintenance(
            @PathVariable long nodeId, @Valid @RequestBody MaintenanceRequest request) {
        return computeNodeService.changeMaintenance(nodeId, request.enabled(), actorUserId());
    }

    @PostMapping("/nodes/{nodeId}/deactivate")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ComputeNodeView deactivateNode(@PathVariable long nodeId) {
        return computeNodeService.deactivate(nodeId, actorUserId());
    }

    @DeleteMapping("/nodes/{nodeId}")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ResponseEntity<Void> deleteNode(@PathVariable long nodeId) {
        computeNodeService.delete(nodeId, actorUserId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/nodes/{nodeId}/probe")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ComputeNodeProbeView probeNode(
            @PathVariable long nodeId, @Valid @RequestBody ProbeRequest request) {
        return computeNodeProbeService.recordProbe(
                nodeId,
                new RecordComputeNodeProbeCommand(
                        request.workerId(),
                        request.securityMode(),
                        request.engines(),
                        request.taskKinds(),
                        request.cpuMillis(),
                        request.memoryBytes(),
                        request.scratchBytes(),
                        request.maxConcurrency(),
                        request.activeJobs(),
                        request.message()),
                actorUserId());
    }

    @PostMapping("/nodes/{nodeId}/health")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ComputeNodeHealthRecordView recordHealth(
            @PathVariable long nodeId, @Valid @RequestBody HealthRequest request) {
        return computeNodeProbeService.recordHealth(
                nodeId, request.status(), request.message(), actorUserId());
    }

    @GetMapping("/nodes/{nodeId}/probes")
    @PreAuthorize("hasAuthority('compute:read')")
    public PageResponse<ComputeNodeProbeView> listProbes(
            @PathVariable long nodeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(computeNodeProbeService.listProbes(nodeId, page, size), view -> view);
    }

    @GetMapping("/nodes/{nodeId}/health-records")
    @PreAuthorize("hasAuthority('compute:read')")
    public PageResponse<ComputeNodeHealthRecordView> listHealthRecords(
            @PathVariable long nodeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(computeNodeProbeService.listHealthRecords(nodeId, page, size), view -> view);
    }

    @PostMapping("/certificates/inspect")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ComputeNodeCertificateView inspectCertificate(
            @Valid @RequestBody InspectCertificateRequest request) {
        return certificateInspector.inspect(request.pem());
    }

    private long actorUserId() {
        return identityService.currentPrincipal().id();
    }

    private static SaveComputeNodeCommand toCommand(SaveNodeRequest request) {
        return new SaveComputeNodeCommand(
                request.name(),
                request.description(),
                request.endpoint(),
                request.poolCode(),
                request.engines(),
                request.taskKinds(),
                request.maxConcurrency(),
                request.cpuMillis(),
                request.memoryBytes(),
                request.scratchBytes());
    }

    public record SaveNodeRequest(
            @NotBlank @Size(max = 100) String name,
            @Size(max = 500) String description,
            @NotBlank @Size(max = 500) String endpoint,
            @NotBlank @Size(max = 100) String poolCode,
            @NotEmpty @Size(max = 50) List<@NotBlank @Size(max = 100) String> engines,
            @NotEmpty @Size(max = 50) List<@NotBlank @Size(max = 100) String> taskKinds,
            @NotNull @Min(1) @Max(10000) Integer maxConcurrency,
            @NotNull @Positive Long cpuMillis,
            @NotNull @Positive Long memoryBytes,
            @NotNull @Positive Long scratchBytes) {
    }

    public record ProbeRequest(
            @NotBlank @Size(max = 100) String workerId,
            @NotBlank @Size(max = 32) String securityMode,
            @NotEmpty @Size(max = 50) List<@NotBlank @Size(max = 100) String> engines,
            @NotEmpty @Size(max = 50) List<@NotBlank @Size(max = 100) String> taskKinds,
            @NotNull @Positive Long cpuMillis,
            @NotNull @Positive Long memoryBytes,
            @NotNull @Positive Long scratchBytes,
            @NotNull @Min(1) @Max(10000) Integer maxConcurrency,
            @NotNull @Min(0) Integer activeJobs,
            @Size(max = 500) String message) {
    }

    public record HealthRequest(
            @NotNull ComputeNodeHealthStatus status, @Size(max = 500) String message) {
    }

    public record MaintenanceRequest(@NotNull Boolean enabled) {
    }

    public record InspectCertificateRequest(@NotBlank @Size(max = 65536) String pem) {
    }
}
