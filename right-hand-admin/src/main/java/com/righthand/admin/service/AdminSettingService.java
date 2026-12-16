package com.righthand.admin.service;

import com.righthand.admin.infrastructure.persistence.AdminSettingEntity;
import com.righthand.admin.infrastructure.persistence.AdminSettingRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AdminSettingService {
    private final AdminSettingRepository repository;
    private final Clock clock;

    public AdminSettingService(AdminSettingRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<SettingView> list(String keyword, int page, int size) {
        Pageable pageable = AdminPaging.validate(page, size);
        Page<AdminSettingEntity> result = StringUtils.hasText(keyword)
                ? repository.findBySettingKeyContainingIgnoreCaseOrDescriptionContainingIgnoreCase(
                        keyword.trim(), keyword.trim(), pageable)
                : repository.findAll(pageable);
        return new PageResult<>(result.getContent().stream().map(AdminSettingService::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public SettingView get(String key) {
        return toView(require(key));
    }

    @Transactional
    public SettingView put(String key, String value, String description, long actorUserId) {
        String normalizedKey = validateKey(key);
        if (value == null) {
            throw new ValidationException("INVALID_SETTING_VALUE", "Setting value is required.");
        }
        String normalizedDescription = description == null ? null : description.trim();
        if (normalizedDescription != null && normalizedDescription.length() > 500) {
            throw new ValidationException("INVALID_SETTING_DESCRIPTION", "Description must be at most 500 characters.");
        }
        Instant now = clock.instant();
        AdminSettingEntity entity = repository.findBySettingKey(normalizedKey)
                .map(existing -> {
                    existing.update(value, normalizedDescription, actorUserId, now);
                    return existing;
                })
                .orElseGet(() -> new AdminSettingEntity(
                        normalizedKey, value, normalizedDescription, actorUserId, now));
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(String key) {
        repository.delete(require(validateKey(key)));
    }

    private AdminSettingEntity require(String key) {
        return repository.findBySettingKey(key)
                .orElseThrow(() -> new NotFoundException("ADMIN_SETTING_NOT_FOUND", "Setting was not found."));
    }

    private static String validateKey(String key) {
        if (!StringUtils.hasText(key) || key.length() > 128) {
            throw new ValidationException("INVALID_SETTING_KEY", "Setting key must be 1 to 128 characters.");
        }
        return key.trim();
    }

    private static SettingView toView(AdminSettingEntity entity) {
        return new SettingView(entity.getId(), entity.getSettingKey(), entity.getSettingValue(),
                entity.getDescription(), entity.getUpdatedBy(), entity.getUpdatedAt());
    }

    public record SettingView(
            Long id, String key, String value, String description, Long updatedBy, Instant updatedAt) {
    }
}
