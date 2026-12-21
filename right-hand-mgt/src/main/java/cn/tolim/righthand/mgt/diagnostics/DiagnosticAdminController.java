package cn.tolim.righthand.mgt.diagnostics;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.diagnostics.DiagnosticService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.result.AjaxResult;
import com.alibaba.fastjson2.JSONObject;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/diagnostics")
@RequiredArgsConstructor
public class DiagnosticAdminController {
    private final DiagnosticService service;

    @GetMapping("/settings")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:view')")
    @Operation(summary = "Reads collection configuration and signature-verified official configuration")
    public AjaxResult settings() {
        return AjaxResult.success(service.view());
    }

    @PutMapping("/settings")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:manage')")
    @Operation(summary = "Modifies the collection switch and AES key")
    public AjaxResult settings(@RequestBody JSONObject body) {
        return AjaxResult.success(service.save(body));
    }

    @PostMapping("/key")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:manage')")
    @Operation(summary = "Securely generates and saves an AES key")
    public AjaxResult key() {
        return AjaxResult.success(service.generateKey());
    }

    @GetMapping("/events")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:view')")
    @Operation(summary = "Reads the error index with pagination without returning diagnostic details")
    public AjaxResult events(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return AjaxResult.success(service.page(page, size));
    }

    @GetMapping("/events/{id}")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:view')")
    @Operation(summary = "Reads the full diagnostic JSON for the specified error")
    public AjaxResult event(@PathVariable String id) {
        return AjaxResult.success(service.detail(id));
    }

    @PostMapping("/applications")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:manage')")
    @Operation(summary = "Submits a manual whitelist request using the server's actual outbound IP")
    public AjaxResult apply(@RequestBody JSONObject body) {
        return AjaxResult.success(service.apply(body));
    }

    @GetMapping("/applications/status")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:view')")
    @Operation(summary = "Query the whitelist request status for this instance")
    public AjaxResult application(@RequestParam(defaultValue = "true") boolean force) {
        return AjaxResult.success(service.access(force));
    }

    @GetMapping("/access")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:view')")
    @Operation(summary = "Verifies the current server's actual egress authorization")
    public AjaxResult access(@RequestParam(defaultValue = "true") boolean force) {
        return AjaxResult.success(service.access(force));
    }

    @PostMapping("/support-verifications")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:manage')")
    @Operation(summary = "Encrypts and submits optional server details for connection validation")
    public AjaxResult verify(@RequestBody JSONObject body) {
        return AjaxResult.success(service.verify(body));
    }

    @GetMapping("/support-verifications/status")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:manage')")
    @Operation(summary = "Queries the verification result of the current connection")
    public AjaxResult verification() {
        return AjaxResult.success(service.verification());
    }

    @PostMapping("/reports")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:send')")
    @Operation(summary = "Atomically submits the asynchronous send task; the same error is not sent repeatedly")
    public AjaxResult send(@RequestBody JSONObject body) {
        return AjaxResult.success(service.send(body));
    }

    @PostMapping("/reports/{id}/retry")
    @PreAuthorize("@ss.hasPermi('right-hand:diagnostics:send')")
    @Operation(
            summary = "Manually query an unknown report, or retry an unconfirmed send using the first saved ciphertext")
    public AjaxResult retry(@PathVariable String id) {
        service.retry(id);
        return AjaxResult.success();
    }

    @ExceptionHandler(ServiceException.class)
    public ResponseEntity<AjaxResult> serviceError(ServiceException error) {
        if (Integer.valueOf(403).equals(error.getCode()))
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(AjaxResult.error(403, error.getMessage()));
        return ResponseEntity.ok(
                error.getCode() == null
                        ? AjaxResult.error(error.getMessage())
                        : AjaxResult.error(error.getCode(), error.getMessage()));
    }
}
