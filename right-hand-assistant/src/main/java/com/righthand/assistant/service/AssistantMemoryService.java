package com.righthand.assistant.service;

import com.righthand.assistant.infrastructure.persistence.AssistantMemoryEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantMemoryRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AssistantMemoryService {
    private static final int MAX_CONTENT_LENGTH = 2000;
    private static final int MAX_PAGE_SIZE = 100;

    private final AssistantMemoryRepository memoryRepository;
    private final Clock clock;

    public AssistantMemoryService(AssistantMemoryRepository memoryRepository, Clock clock) {
        this.memoryRepository = memoryRepository;
        this.clock = clock;
    }

    @Transactional
    public AssistantMemoryView create(String content, LocalPrincipal actor) {
        String normalizedContent = validateContent(content);
        Instant now = clock.instant();
        AssistantMemoryEntity memory = memoryRepository.save(
                new AssistantMemoryEntity(actor.id(), normalizedContent, null, now));
        return toView(memory);
    }

    @Transactional(readOnly = true)
    public PageResult<AssistantMemoryView> list(int page, int size, LocalPrincipal actor) {
        validatePage(page, size);
        Page<AssistantMemoryEntity> memories = memoryRepository.findByOwnerUserIdOrderByCreatedAtDescIdDesc(
                actor.id(), PageRequest.of(page, size));
        List<AssistantMemoryView> items = memories.stream().map(AssistantMemoryService::toView).toList();
        return new PageResult<>(items, page, size, memories.getTotalElements());
    }

    @Transactional
    public void delete(long memoryId, LocalPrincipal actor) {
        AssistantMemoryEntity memory = memoryRepository.findByIdAndOwnerUserId(memoryId, actor.id())
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_MEMORY_NOT_FOUND", "Assistant memory was not found."));
        memoryRepository.delete(memory);
    }

    private static String validateContent(String content) {
        if (!StringUtils.hasText(content) || content.length() > MAX_CONTENT_LENGTH) {
            throw new ValidationException(
                    "INVALID_MEMORY_CONTENT",
                    "Memory content must be between 1 and 2000 characters.");
        }
        return content;
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static AssistantMemoryView toView(AssistantMemoryEntity memory) {
        return new AssistantMemoryView(
                memory.getId(),
                memory.getOwnerUserId(),
                memory.getContent(),
                memory.getSourceRunId(),
                memory.getCreatedAt(),
                memory.getUpdatedAt());
    }
}
