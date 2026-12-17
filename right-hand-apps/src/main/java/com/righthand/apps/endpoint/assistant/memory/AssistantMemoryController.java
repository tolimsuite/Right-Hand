package com.righthand.apps.endpoint.assistant.memory;

import com.righthand.assistant.service.memory.AssistantMemoryService;
import com.righthand.assistant.service.memory.AssistantMemoryView;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant/memories")
public class AssistantMemoryController {
    private final AssistantMemoryService assistantMemoryService;
    private final IdentityService identityService;

    public AssistantMemoryController(
            AssistantMemoryService assistantMemoryService, IdentityService identityService) {
        this.assistantMemoryService = assistantMemoryService;
        this.identityService = identityService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('assistant:write')")
    public ResponseEntity<AssistantMemoryResponse> create(
            @Valid @RequestBody SaveAssistantMemoryRequest request) {
        AssistantMemoryView memory = assistantMemoryService.create(
                request.content(), identityService.currentPrincipal());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{memoryId}")
                .buildAndExpand(memory.id())
                .toUri();
        return ResponseEntity.created(location).body(toResponse(memory));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<AssistantMemoryResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                assistantMemoryService.list(page, size, identityService.currentPrincipal()),
                AssistantMemoryController::toResponse);
    }

    @DeleteMapping("/{memoryId}")
    @PreAuthorize("hasAuthority('assistant:write')")
    public ResponseEntity<Void> delete(@PathVariable long memoryId) {
        assistantMemoryService.delete(memoryId, identityService.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    private static AssistantMemoryResponse toResponse(AssistantMemoryView memory) {
        return new AssistantMemoryResponse(
                memory.id(),
                memory.ownerUserId(),
                memory.content(),
                memory.sourceRunId(),
                memory.createdAt(),
                memory.updatedAt());
    }

    public record SaveAssistantMemoryRequest(@NotBlank @Size(max = 2000) String content) {
    }

    public record AssistantMemoryResponse(
            long id,
            long ownerUserId,
            String content,
            Long sourceRunId,
            Instant createdAt,
            Instant updatedAt) {
    }
}
