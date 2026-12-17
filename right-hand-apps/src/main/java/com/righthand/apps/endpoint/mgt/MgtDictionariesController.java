package com.righthand.apps.endpoint.mgt;

import com.righthand.mgt.service.operations.MgtDictionaryService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/mgt")
public class MgtDictionariesController {
    private final MgtDictionaryService dictionaryService;

    public MgtDictionariesController(MgtDictionaryService dictionaryService) {
        this.dictionaryService = dictionaryService;
    }

    @GetMapping("/dictionaries")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public PageResponse<DictTypeResponse> listTypes(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(dictionaryService.listTypes(keyword, page, size), MgtDictionariesController::toType);
    }

    @PostMapping("/dictionaries")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public ResponseEntity<DictTypeResponse> createType(@Valid @RequestBody CreateDictTypeRequest request) {
        MgtDictionaryService.DictTypeView created = dictionaryService.createType(
                request.code(), request.name(), request.description());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{typeId}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(toType(created));
    }

    @GetMapping("/dictionaries/{typeId}")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public DictTypeResponse getType(@PathVariable long typeId) {
        return toType(dictionaryService.getType(typeId).type());
    }

    @PutMapping("/dictionaries/{typeId}")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public DictTypeResponse updateType(@PathVariable long typeId, @Valid @RequestBody UpdateDictTypeRequest request) {
        return toType(dictionaryService.updateType(typeId, request.name(), request.description()));
    }

    @DeleteMapping("/dictionaries/{typeId}")
    @PreAuthorize("hasAuthority('mgt:manage')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteType(@PathVariable long typeId) {
        dictionaryService.deleteType(typeId);
    }

    @GetMapping("/dictionaries/{typeId}/entries")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public PageResponse<DictEntryResponse> listEntries(
            @PathVariable long typeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(dictionaryService.listEntries(typeId, page, size),
                MgtDictionariesController::toEntry);
    }

    @PostMapping("/dictionaries/{typeId}/entries")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public ResponseEntity<DictEntryResponse> createEntry(
            @PathVariable long typeId, @Valid @RequestBody DictEntryRequest request) {
        MgtDictionaryService.DictEntryView created = dictionaryService.createEntry(
                typeId, request.label(), request.value(), request.sortOrder(),
                request.enabled() == null || request.enabled());
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(ApiPaths.API_PATH + "/mgt/dictionary-entries/{entryId}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(toEntry(created));
    }

    @PutMapping("/dictionary-entries/{entryId}")
    @PreAuthorize("hasAuthority('mgt:manage')")
    public DictEntryResponse updateEntry(
            @PathVariable long entryId, @Valid @RequestBody DictEntryRequest request) {
        return toEntry(dictionaryService.updateEntry(
                entryId, request.label(), request.value(), request.sortOrder(),
                request.enabled() == null || request.enabled()));
    }

    @DeleteMapping("/dictionary-entries/{entryId}")
    @PreAuthorize("hasAuthority('mgt:manage')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEntry(@PathVariable long entryId) {
        dictionaryService.deleteEntry(entryId);
    }

    private static DictTypeResponse toType(MgtDictionaryService.DictTypeView view) {
        return new DictTypeResponse(view.id(), view.code(), view.name(), view.description(),
                view.createdAt(), view.updatedAt());
    }

    private static DictEntryResponse toEntry(MgtDictionaryService.DictEntryView view) {
        return new DictEntryResponse(view.id(), view.typeId(), view.label(), view.value(),
                view.sortOrder(), view.enabled(), view.createdAt(), view.updatedAt());
    }

    public record CreateDictTypeRequest(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 128) String name,
            @Size(max = 500) String description) {
    }

    public record UpdateDictTypeRequest(
            @NotBlank @Size(max = 128) String name,
            @Size(max = 500) String description) {
    }

    public record DictEntryRequest(
            @NotBlank @Size(max = 128) String label,
            @NotBlank @Size(max = 128) String value,
            int sortOrder,
            Boolean enabled) {
    }

    public record DictTypeResponse(
            Long id, String code, String name, String description, Instant createdAt, Instant updatedAt) {
    }

    public record DictEntryResponse(
            Long id, long typeId, String label, String value, int sortOrder, boolean enabled,
            Instant createdAt, Instant updatedAt) {
    }
}
