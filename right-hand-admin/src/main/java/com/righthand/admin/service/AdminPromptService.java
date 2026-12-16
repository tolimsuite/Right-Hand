package com.righthand.admin.service;

import com.righthand.admin.infrastructure.persistence.AdminPromptEntity;
import com.righthand.admin.infrastructure.persistence.AdminPromptRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AdminPromptService {
    private final AdminPromptRepository repository;
    private final Clock clock;

    public AdminPromptService(AdminPromptRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<PromptView> list(int page, int size) {
        Page<AdminPromptEntity> result = repository.findAll(AdminPaging.validate(page, size));
        return new PageResult<>(result.getContent().stream().map(AdminPromptService::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<PromptView> listEnabled() {
        return repository.findByEnabledTrueOrderByUpdatedAtDescIdDesc().stream()
                .map(AdminPromptService::toView).toList();
    }

    @Transactional
    public PromptView create(PromptCommand command) {
        validate(command);
        return toView(repository.save(new AdminPromptEntity(
                command.title().trim(), command.content(), trimToNull(command.category()),
                trimToNull(command.tags()), command.enabled(), clock.instant())));
    }

    @Transactional
    public PromptView update(long id, PromptCommand command) {
        AdminPromptEntity entity = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("ADMIN_PROMPT_NOT_FOUND", "Prompt was not found."));
        validate(command);
        entity.update(command.title().trim(), command.content(), trimToNull(command.category()),
                trimToNull(command.tags()), command.enabled(), clock.instant());
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new NotFoundException("ADMIN_PROMPT_NOT_FOUND", "Prompt was not found.");
        }
        repository.deleteById(id);
    }

    private static void validate(PromptCommand command) {
        if (!StringUtils.hasText(command.title()) || command.title().trim().length() > 200) {
            throw new ValidationException("INVALID_PROMPT_TITLE", "Prompt title must be 1 to 200 characters.");
        }
        if (!StringUtils.hasText(command.content())) {
            throw new ValidationException("INVALID_PROMPT_CONTENT", "Prompt content is required.");
        }
        if (command.category() != null && command.category().trim().length() > 64) {
            throw new ValidationException("INVALID_PROMPT_CATEGORY", "Prompt category must be at most 64 characters.");
        }
        if (command.tags() != null && command.tags().trim().length() > 500) {
            throw new ValidationException("INVALID_PROMPT_TAGS", "Prompt tags must be at most 500 characters.");
        }
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static PromptView toView(AdminPromptEntity entity) {
        return new PromptView(entity.getId(), entity.getTitle(), entity.getContent(), entity.getCategory(),
                entity.getTags(), entity.isEnabled(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    public record PromptCommand(String title, String content, String category, String tags, boolean enabled) {
    }

    public record PromptView(
            Long id, String title, String content, String category, String tags, boolean enabled,
            Instant createdAt, Instant updatedAt) {
    }
}
