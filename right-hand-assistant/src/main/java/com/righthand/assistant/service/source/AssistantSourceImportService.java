package com.righthand.assistant.service.source;

import com.righthand.assistant.entity.session.AssistantSessionEntity;
import com.righthand.assistant.entity.source.AssistantSourceImportEntity;
import com.righthand.assistant.entity.source.AssistantSourceImportPartEntity;
import com.righthand.assistant.repository.source.AssistantSourceImportPartRepository;
import com.righthand.assistant.repository.source.AssistantSourceImportRepository;
import com.righthand.assistant.service.session.AssistantAccessService;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AssistantSourceImportService {
    private static final int CHUNK_SIZE = 1000;
    private static final int MAX_CONTENT_LENGTH = 500_000;
    private static final String STATUS_PROCESSING = "PROCESSING";
    private static final String PART_PENDING = "PENDING";

    private final AssistantAccessService access;
    private final AssistantSourceImportRepository importRepository;
    private final AssistantSourceImportPartRepository partRepository;
    private final Clock clock;

    public AssistantSourceImportService(
            AssistantAccessService access,
            AssistantSourceImportRepository importRepository,
            AssistantSourceImportPartRepository partRepository,
            Clock clock) {
        this.access = access;
        this.importRepository = importRepository;
        this.partRepository = partRepository;
        this.clock = clock;
    }

    @Transactional
    public SourceImportDetailView upload(
            long sessionId,
            String clientRequestId,
            String filename,
            String contentType,
            String title,
            String content,
            LocalPrincipal actor) {
        if (!StringUtils.hasText(filename) || filename.trim().length() > 255) {
            throw new ValidationException(
                    "INVALID_SOURCE_FILENAME", "Source filename must be between 1 and 255 characters.");
        }
        if (!StringUtils.hasText(content) || content.length() > MAX_CONTENT_LENGTH) {
            throw new ValidationException(
                    "INVALID_SOURCE_CONTENT", "Source content must be between 1 and 500000 characters.");
        }
        String normalizedContentType = StringUtils.hasText(contentType)
                ? contentType.trim()
                : "application/octet-stream";
        if (normalizedContentType.length() > 128) {
            throw new ValidationException(
                    "INVALID_SOURCE_CONTENT_TYPE", "contentType must not exceed 128 characters.");
        }
        String normalizedTitle = access.validateOptionalText(title, "title", 255);
        String normalizedClientRequestId = AssistantAccessService.validateClientRequestId(clientRequestId);
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        AssistantSourceImportEntity existing = importRepository
                .findByOwnerUserIdAndClientRequestId(session.getOwnerUserId(), normalizedClientRequestId)
                .orElse(null);
        if (existing != null) {
            if (existing.getSessionId() != sessionId
                    || !existing.getFilename().equals(filename.trim())
                    || !existing.getContent().equals(content)) {
                throw new ConflictException(
                        "ASSISTANT_SOURCE_IMPORT_IDEMPOTENCY_CONFLICT",
                        "The clientRequestId was already used with a different source import.");
            }
            return detailView(existing);
        }
        List<String> chunks = split(content);
        Instant now = clock.instant();
        AssistantSourceImportEntity sourceImport = importRepository.save(new AssistantSourceImportEntity(
                sessionId,
                session.getOwnerUserId(),
                normalizedClientRequestId,
                filename.trim(),
                normalizedContentType,
                normalizedTitle,
                content,
                content.getBytes(StandardCharsets.UTF_8).length,
                chunks.size(),
                now));
        List<AssistantSourceImportPartEntity> parts = new ArrayList<>();
        for (int index = 0; index < chunks.size(); index++) {
            parts.add(new AssistantSourceImportPartEntity(
                    sourceImport.getId(), index, chunks.get(index), now));
        }
        partRepository.saveAll(parts);
        access.recordEvent(
                session,
                null,
                "SOURCE_IMPORT_UPLOADED",
                Map.of("importId", sourceImport.getId(), "totalParts", sourceImport.getTotalParts()));
        return toDetailView(sourceImport, parts);
    }

    @Transactional(readOnly = true)
    public PageResult<SourceImportView> page(
            long sessionId, int page, int size, LocalPrincipal actor) {
        access.requireSession(sessionId, actor);
        AssistantAccessService.validatePage(page, size);
        Page<AssistantSourceImportEntity> imports =
                importRepository.findBySessionIdOrderByIdDesc(sessionId, PageRequest.of(page, size));
        return new PageResult<>(
                imports.getContent().stream().map(this::toView).toList(),
                page,
                size,
                imports.getTotalElements());
    }

    @Transactional(readOnly = true)
    public SourceImportDetailView detail(long importId, LocalPrincipal actor) {
        AssistantSourceImportEntity sourceImport = requireImport(importId);
        access.requireSession(sourceImport.getSessionId(), actor);
        return detailView(sourceImport);
    }

    @Transactional(readOnly = true)
    public SourceImportCommandView command(long importId, LocalPrincipal actor) {
        AssistantSourceImportEntity sourceImport = requireImport(importId);
        access.requireSession(sourceImport.getSessionId(), actor);
        List<String> allowedCommands = new ArrayList<>();
        String nextAction = "NONE";
        if (STATUS_PROCESSING.equals(sourceImport.getStatus())) {
            allowedCommands.add("ADVANCE");
            allowedCommands.add("CANCEL");
            nextAction = "ADVANCE";
        }
        return new SourceImportCommandView(
                sourceImport.getId(),
                sourceImport.getStatus(),
                sourceImport.getRevision(),
                sourceImport.getProcessedParts(),
                sourceImport.getTotalParts(),
                nextAction,
                List.copyOf(allowedCommands));
    }

    @Transactional(readOnly = true)
    public PageResult<PartView> content(
            long importId, int page, int size, LocalPrincipal actor) {
        AssistantSourceImportEntity sourceImport = requireImport(importId);
        access.requireSession(sourceImport.getSessionId(), actor);
        AssistantAccessService.validatePage(page, size);
        Page<AssistantSourceImportPartEntity> parts = partRepository
                .findByImportIdOrderByPartIndexAsc(importId, PageRequest.of(page, size));
        return new PageResult<>(
                parts.getContent().stream().map(AssistantSourceImportService::toPartView).toList(),
                page,
                size,
                parts.getTotalElements());
    }

    @Transactional
    public SourceImportDetailView advance(
            long importId, Long expectedRevision, Integer requestedMaxParts, LocalPrincipal actor) {
        AssistantSourceImportEntity sourceImport = requireImportForUpdate(importId);
        AssistantSessionEntity session = access.requireSession(sourceImport.getSessionId(), actor);
        if (!STATUS_PROCESSING.equals(sourceImport.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_SOURCE_IMPORT_NOT_PROCESSING",
                    "Only a processing source import can be advanced.");
        }
        if (expectedRevision != null && expectedRevision != sourceImport.getRevision()) {
            throw new ConflictException(
                    "ASSISTANT_SOURCE_IMPORT_REVISION_CONFLICT",
                    "The source import was changed by another request.");
        }
        int maxParts = requestedMaxParts == null ? 20 : requestedMaxParts;
        if (maxParts < 1 || maxParts > 100) {
            throw new ValidationException("INVALID_MAX_PARTS", "maxParts must be between 1 and 100.");
        }
        List<AssistantSourceImportPartEntity> pending = partRepository
                .findByImportIdAndStatusOrderByPartIndexAsc(
                        importId, PART_PENDING, PageRequest.of(0, maxParts));
        Instant now = clock.instant();
        for (AssistantSourceImportPartEntity part : pending) {
            part.markProcessed(now);
        }
        partRepository.saveAll(pending);
        sourceImport.advanceTo(sourceImport.getProcessedParts() + pending.size(), now);
        importRepository.save(sourceImport);
        access.recordEvent(
                session,
                null,
                "SOURCE_IMPORT_ADVANCED",
                Map.of(
                        "importId", importId,
                        "processedParts", sourceImport.getProcessedParts(),
                        "revision", sourceImport.getRevision()));
        return detailView(sourceImport);
    }

    @Transactional
    public SourceImportDetailView cancel(
            long importId, Long expectedRevision, LocalPrincipal actor) {
        AssistantSourceImportEntity sourceImport = requireImportForUpdate(importId);
        AssistantSessionEntity session = access.requireSession(sourceImport.getSessionId(), actor);
        if (!STATUS_PROCESSING.equals(sourceImport.getStatus())) {
            throw new ConflictException(
                    "ASSISTANT_SOURCE_IMPORT_NOT_CANCELLABLE",
                    "Only a processing source import can be cancelled.");
        }
        if (expectedRevision != null && expectedRevision != sourceImport.getRevision()) {
            throw new ConflictException(
                    "ASSISTANT_SOURCE_IMPORT_REVISION_CONFLICT",
                    "The source import was changed by another request.");
        }
        sourceImport.cancel(clock.instant());
        importRepository.save(sourceImport);
        access.recordEvent(
                session,
                null,
                "SOURCE_IMPORT_CANCELLED",
                Map.of("importId", importId, "revision", sourceImport.getRevision()));
        return detailView(sourceImport);
    }

    private AssistantSourceImportEntity requireImport(long importId) {
        return importRepository.findById(importId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_SOURCE_IMPORT_NOT_FOUND", "Assistant source import was not found."));
    }

    private AssistantSourceImportEntity requireImportForUpdate(long importId) {
        return importRepository.findByIdForUpdate(importId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_SOURCE_IMPORT_NOT_FOUND", "Assistant source import was not found."));
    }

    private static List<String> split(String content) {
        List<String> chunks = new ArrayList<>();
        for (int offset = 0; offset < content.length(); offset += CHUNK_SIZE) {
            chunks.add(content.substring(offset, Math.min(content.length(), offset + CHUNK_SIZE)));
        }
        return chunks;
    }

    private SourceImportDetailView detailView(AssistantSourceImportEntity sourceImport) {
        List<AssistantSourceImportPartEntity> parts =
                partRepository.findByImportIdOrderByPartIndexAsc(sourceImport.getId());
        return toDetailView(sourceImport, parts);
    }

    private SourceImportDetailView toDetailView(
            AssistantSourceImportEntity sourceImport, List<AssistantSourceImportPartEntity> parts) {
        return new SourceImportDetailView(
                sourceImport.getId(),
                sourceImport.getSessionId(),
                sourceImport.getOwnerUserId(),
                sourceImport.getClientRequestId(),
                sourceImport.getFilename(),
                sourceImport.getContentType(),
                sourceImport.getTitle(),
                sourceImport.getTotalBytes(),
                sourceImport.getTotalParts(),
                sourceImport.getProcessedParts(),
                sourceImport.getStatus(),
                sourceImport.getRevision(),
                sourceImport.getCompletedAt(),
                sourceImport.getCreatedAt(),
                sourceImport.getUpdatedAt(),
                parts.stream().map(AssistantSourceImportService::toPartView).toList());
    }

    private SourceImportView toView(AssistantSourceImportEntity sourceImport) {
        return new SourceImportView(
                sourceImport.getId(),
                sourceImport.getSessionId(),
                sourceImport.getOwnerUserId(),
                sourceImport.getClientRequestId(),
                sourceImport.getFilename(),
                sourceImport.getContentType(),
                sourceImport.getTitle(),
                sourceImport.getTotalBytes(),
                sourceImport.getTotalParts(),
                sourceImport.getProcessedParts(),
                sourceImport.getStatus(),
                sourceImport.getRevision(),
                sourceImport.getCompletedAt(),
                sourceImport.getCreatedAt(),
                sourceImport.getUpdatedAt());
    }

    private static PartView toPartView(AssistantSourceImportPartEntity part) {
        return new PartView(
                part.getId(),
                part.getImportId(),
                part.getPartIndex(),
                part.getContent(),
                part.getStatus(),
                part.getCreatedAt(),
                part.getUpdatedAt());
    }

    public record SourceImportView(
            long id,
            long sessionId,
            long ownerUserId,
            String clientRequestId,
            String filename,
            String contentType,
            String title,
            int totalBytes,
            int totalParts,
            int processedParts,
            String status,
            long revision,
            Instant completedAt,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record SourceImportDetailView(
            long id,
            long sessionId,
            long ownerUserId,
            String clientRequestId,
            String filename,
            String contentType,
            String title,
            int totalBytes,
            int totalParts,
            int processedParts,
            String status,
            long revision,
            Instant completedAt,
            Instant createdAt,
            Instant updatedAt,
            List<PartView> parts) {
    }

    public record PartView(
            long id,
            long importId,
            int partIndex,
            String content,
            String status,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record SourceImportCommandView(
            long importId,
            String status,
            long revision,
            int processedParts,
            int totalParts,
            String nextAction,
            List<String> allowedCommands) {
    }
}
