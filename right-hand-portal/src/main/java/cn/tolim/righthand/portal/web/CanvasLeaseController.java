package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.lease.EditLeaseService;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.request.dto.LeaseAcquireRequest;
import cn.tolim.righthand.request.dto.LeaseRenewRequest;
import cn.tolim.righthand.request.dto.LeaseView;
import cn.tolim.righthand.request.web.ApiRoutes;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Duration;

@RestController
@RequestMapping(ApiRoutes.CANVAS_LEASES)
public class CanvasLeaseController {

    private final EditLeaseService leaseService;

    public CanvasLeaseController(EditLeaseService leaseService) {
        this.leaseService = Validate.notNull(leaseService, "leaseService");
    }

    @Operation(summary = "获取节点编辑租约")
    @PostMapping
    public ResponseEntity<LeaseView> acquire(@PathVariable("canvasId") String canvasId,
                                             @Valid @RequestBody LeaseAcquireRequest request,
                                             Authentication authentication) {
        EditLeaseService.LeaseGrant grant = leaseService.acquire(Id.of(canvasId),
                Id.of(request.nodeId()), actor(authentication), ttl(request.ttlSeconds()));
        return ResponseEntity.created(URI.create(ApiRoutes.CANVASES + "/" + canvasId + "/leases/"
                + grant.nodeId().value())).body(toView(grant));
    }

    @Operation(summary = "续订节点编辑租约")
    @PutMapping("/{nodeId}")
    public LeaseView renew(@PathVariable("canvasId") String canvasId,
                           @PathVariable("nodeId") String nodeId,
                           @Valid @RequestBody LeaseRenewRequest request,
                           Authentication authentication) {
        return toView(leaseService.renew(Id.of(canvasId), Id.of(nodeId), request.token(),
                actor(authentication), ttl(request.ttlSeconds())));
    }

    @Operation(summary = "释放节点编辑租约")
    @DeleteMapping("/{nodeId}")
    public ResponseEntity<Void> release(@PathVariable("canvasId") String canvasId,
                                        @PathVariable("nodeId") String nodeId,
                                        @RequestParam(name = "token", required = false) String token,
                                        Authentication authentication) {
        leaseService.release(Id.of(canvasId), Id.of(nodeId), Validate.notBlank(token, "token"),
                actor(authentication));
        return ResponseEntity.noContent().build();
    }

    private static String actor(Authentication authentication) {
        if (authentication == null) {
            throw new BizException(CommunalErrorCode.UNAUTHENTICATED);
        }
        String subject = authentication.getName();
        if (subject == null || subject.isBlank()) {
            throw new BizException(CommunalErrorCode.UNAUTHENTICATED);
        }
        return subject;
    }

    private static Duration ttl(Long ttlSeconds) {
        return ttlSeconds == null ? EditLeaseService.DEFAULT_TTL : Duration.ofSeconds(ttlSeconds);
    }

    private static LeaseView toView(EditLeaseService.LeaseGrant grant) {
        return new LeaseView(grant.nodeId().value(), grant.token(), grant.expiresAt().toString());
    }
}
