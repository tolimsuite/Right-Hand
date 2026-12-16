package com.righthand.admin.service;

import com.righthand.admin.infrastructure.persistence.AdminFaqEntity;
import com.righthand.admin.infrastructure.persistence.AdminFaqRepository;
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
public class AdminFaqService {
    private final AdminFaqRepository repository;
    private final Clock clock;

    public AdminFaqService(AdminFaqRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<FaqView> list(int page, int size) {
        Page<AdminFaqEntity> result = repository.findAll(AdminPaging.validate(page, size));
        return new PageResult<>(result.getContent().stream().map(AdminFaqService::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<FaqView> listEnabled() {
        return repository.findByEnabledTrueOrderBySortOrderAscIdAsc().stream()
                .map(AdminFaqService::toView).toList();
    }

    @Transactional
    public FaqView create(FaqCommand command) {
        validate(command);
        return toView(repository.save(new AdminFaqEntity(
                command.question().trim(), command.answer(), trimToNull(command.category()),
                command.sortOrder(), command.enabled(), clock.instant())));
    }

    @Transactional
    public FaqView update(long id, FaqCommand command) {
        AdminFaqEntity entity = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("ADMIN_FAQ_NOT_FOUND", "FAQ was not found."));
        validate(command);
        entity.update(command.question().trim(), command.answer(), trimToNull(command.category()),
                command.sortOrder(), command.enabled(), clock.instant());
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new NotFoundException("ADMIN_FAQ_NOT_FOUND", "FAQ was not found.");
        }
        repository.deleteById(id);
    }

    private static void validate(FaqCommand command) {
        if (!StringUtils.hasText(command.question()) || command.question().trim().length() > 500) {
            throw new ValidationException("INVALID_FAQ_QUESTION", "FAQ question must be 1 to 500 characters.");
        }
        if (!StringUtils.hasText(command.answer())) {
            throw new ValidationException("INVALID_FAQ_ANSWER", "FAQ answer is required.");
        }
        if (command.category() != null && command.category().trim().length() > 64) {
            throw new ValidationException("INVALID_FAQ_CATEGORY", "FAQ category must be at most 64 characters.");
        }
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static FaqView toView(AdminFaqEntity entity) {
        return new FaqView(entity.getId(), entity.getQuestion(), entity.getAnswer(), entity.getCategory(),
                entity.getSortOrder(), entity.isEnabled(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    public record FaqCommand(String question, String answer, String category, int sortOrder, boolean enabled) {
    }

    public record FaqView(
            Long id, String question, String answer, String category, int sortOrder, boolean enabled,
            Instant createdAt, Instant updatedAt) {
    }
}
