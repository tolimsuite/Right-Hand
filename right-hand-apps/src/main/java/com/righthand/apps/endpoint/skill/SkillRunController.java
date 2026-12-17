package com.righthand.apps.endpoint.skill;

import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import com.righthand.skill.service.run.SkillExecutionService;
import com.righthand.skill.service.run.SkillInputValue;
import com.righthand.skill.service.run.SkillRunStepView;
import com.righthand.skill.service.run.SkillRunView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.List;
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
@RequestMapping(ApiPaths.API_PATH)
public class SkillRunController {
    private static final int MAX_INPUT_LENGTH = 100_000;
    private static final int MAX_INPUT_NAME_LENGTH = 128;
    private static final int MAX_INPUT_VALUE_LENGTH = 2000;

    private final SkillExecutionService skillExecutionService;
    private final IdentityService identityService;

    public SkillRunController(SkillExecutionService skillExecutionService, IdentityService identityService) {
        this.skillExecutionService = skillExecutionService;
        this.identityService = identityService;
    }

    @PostMapping("/skill-versions/{versionId}/runs")
    @PreAuthorize("hasAuthority('skill:execute')")
    public ResponseEntity<SkillRunResponse> create(
            @PathVariable long versionId, @Valid @RequestBody CreateSkillRunRequest request) {
        List<SkillInputValue> inputValues = request.inputValues() == null
                ? List.of()
                : request.inputValues().stream().map(SkillRunController::toInputValue).toList();
        SkillRunView run = skillExecutionService.complete(
                versionId,
                request.modelCode(),
                request.input(),
                request.clientRequestId(),
                inputValues,
                identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/skill-runs/{runId}")
                .buildAndExpand(run.id())
                .toUri();
        return ResponseEntity.created(location).body(toResponse(run));
    }

    @GetMapping("/skill-runs/{runId}")
    @PreAuthorize("hasAuthority('skill:read')")
    public SkillRunResponse get(@PathVariable long runId) {
        return toResponse(skillExecutionService.getRun(runId, identityService.currentPrincipal()));
    }

    @GetMapping("/skill-runs")
    @PreAuthorize("hasAuthority('skill:read')")
    public PageResponse<SkillRunResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                skillExecutionService.listRuns(page, size, identityService.currentPrincipal()),
                SkillRunController::toResponse);
    }

    @PostMapping("/skill-runs/{runId}/provide-input")
    @PreAuthorize("hasAuthority('skill:execute')")
    public SkillRunResponse provideInput(
            @PathVariable long runId, @Valid @RequestBody ProvideSkillInputRequest request) {
        List<SkillInputValue> values = request.values().stream()
                .map(SkillRunController::toInputValue)
                .toList();
        return toResponse(
                skillExecutionService.provideInput(runId, values, identityService.currentPrincipal()));
    }

    @PostMapping("/skill-runs/{runId}/cancel")
    @PreAuthorize("hasAuthority('skill:execute')")
    public SkillRunResponse cancel(@PathVariable long runId) {
        return toResponse(skillExecutionService.cancel(runId, identityService.currentPrincipal()));
    }

    private static SkillInputValue toInputValue(SkillInputValueRequest value) {
        return new SkillInputValue(value.name(), value.value());
    }

    private static SkillRunResponse toResponse(SkillRunView run) {
        return new SkillRunResponse(
                run.id(),
                run.skillId(),
                run.skillVersionId(),
                run.ownerUserId(),
                run.modelCode(),
                run.clientRequestId(),
                run.input(),
                run.output(),
                run.status(),
                run.billingStatus(),
                run.unitCost(),
                run.actualCost(),
                run.errorCode(),
                run.errorMessage(),
                run.createdAt(),
                run.updatedAt(),
                run.currentStep(),
                run.totalSteps(),
                run.missingInputs(),
                run.inputValues().stream()
                        .map(value -> new SkillInputValueResponse(value.name(), value.value()))
                        .toList(),
                run.steps().stream().map(SkillRunController::toStepResponse).toList());
    }

    private static SkillRunStepResponse toStepResponse(SkillRunStepView step) {
        return new SkillRunStepResponse(
                step.id(),
                step.stepNo(),
                step.instruction(),
                step.output(),
                step.status(),
                step.errorCode(),
                step.errorMessage(),
                step.createdAt(),
                step.updatedAt());
    }

    public record CreateSkillRunRequest(
            @NotBlank @Size(max = 128) String modelCode,
            @NotBlank @Size(max = MAX_INPUT_LENGTH) String input,
            @NotBlank @Size(max = 128) String clientRequestId,
            @Valid List<@NotNull SkillInputValueRequest> inputValues) {
    }

    public record ProvideSkillInputRequest(
            @NotNull @Valid List<@NotNull SkillInputValueRequest> values) {
    }

    public record SkillInputValueRequest(
            @NotBlank @Size(max = MAX_INPUT_NAME_LENGTH) String name,
            @NotNull @Size(max = MAX_INPUT_VALUE_LENGTH) String value) {
    }

    public record SkillInputValueResponse(String name, String value) {
    }

    public record SkillRunStepResponse(
            long id,
            int stepNo,
            String instruction,
            String output,
            String status,
            String errorCode,
            String errorMessage,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record SkillRunResponse(
            long id,
            long skillId,
            long skillVersionId,
            long ownerUserId,
            String modelCode,
            String clientRequestId,
            String input,
            String output,
            String status,
            String billingStatus,
            BigDecimal unitCost,
            BigDecimal actualCost,
            String errorCode,
            String errorMessage,
            Instant createdAt,
            Instant updatedAt,
            int currentStep,
            int totalSteps,
            List<String> missingInputs,
            List<SkillInputValueResponse> inputValues,
            List<SkillRunStepResponse> steps) {
    }
}
