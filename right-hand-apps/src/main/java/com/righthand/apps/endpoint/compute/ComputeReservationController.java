package com.righthand.apps.endpoint.compute;

import com.righthand.compute.service.reservation.ComputeQueueView;
import com.righthand.compute.service.reservation.ComputeReservationService;
import com.righthand.compute.service.reservation.ComputeReservationView;
import com.righthand.compute.service.reservation.CreateComputeReservationCommand;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/compute")
public class ComputeReservationController {
    private final ComputeReservationService reservationService;
    private final IdentityService identityService;

    public ComputeReservationController(
            ComputeReservationService reservationService, IdentityService identityService) {
        this.reservationService = reservationService;
        this.identityService = identityService;
    }

    @PostMapping("/reservations")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ResponseEntity<ComputeReservationView> createReservation(
            @Valid @RequestBody CreateReservationRequest request) {
        ComputeReservationView view = reservationService.create(
                new CreateComputeReservationCommand(
                        request.requestKey(),
                        request.taskKey(),
                        request.projectKey(),
                        request.poolCode(),
                        request.engine(),
                        request.taskKind(),
                        request.cpuMillis(),
                        request.memoryBytes(),
                        request.scratchBytes()),
                identityService.currentPrincipal().id());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{reservationId}")
                .buildAndExpand(view.id())
                .toUri();
        return ResponseEntity.created(location).body(view);
    }

    @GetMapping("/reservations")
    @PreAuthorize("hasAuthority('compute:read')")
    public PageResponse<ComputeReservationView> listReservations(
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String poolCode,
            @RequestParam(required = false) String engine,
            @RequestParam(required = false) String taskKind,
            @RequestParam(required = false) String taskKey,
            @RequestParam(required = false) Long nodeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                reservationService.list(
                        state, poolCode, engine, taskKind, taskKey, nodeId, page, size),
                view -> view);
    }

    @GetMapping("/reservations/{reservationId}")
    @PreAuthorize("hasAuthority('compute:read')")
    public ComputeReservationView getReservation(@PathVariable long reservationId) {
        return reservationService.get(reservationId);
    }

    @PostMapping("/reservations/{reservationId}/cancel")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ComputeReservationView cancelReservation(@PathVariable long reservationId) {
        return reservationService.cancel(reservationId, identityService.currentPrincipal().id());
    }

    @PostMapping("/reservations/{reservationId}/complete")
    @PreAuthorize("hasAuthority('compute:manage')")
    public ComputeReservationView completeReservation(@PathVariable long reservationId) {
        return reservationService.complete(reservationId, identityService.currentPrincipal().id());
    }

    @GetMapping("/queue")
    @PreAuthorize("hasAuthority('compute:read')")
    public PageResponse<ComputeQueueView> listQueue(
            @RequestParam(required = false) String poolCode,
            @RequestParam(required = false) String engine,
            @RequestParam(required = false) String taskKind,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                reservationService.listQueue(poolCode, engine, taskKind, page, size), view -> view);
    }

    public record CreateReservationRequest(
            @NotBlank @Size(max = 100) String requestKey,
            @NotBlank @Size(max = 100) String taskKey,
            @NotBlank @Size(max = 100) String projectKey,
            @NotBlank @Size(max = 100) String poolCode,
            @NotBlank @Size(max = 100) String engine,
            @NotBlank @Size(max = 100) String taskKind,
            @NotNull @Positive Long cpuMillis,
            @NotNull @Positive Long memoryBytes,
            @NotNull @Positive Long scratchBytes) {
    }
}
