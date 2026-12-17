package com.righthand.mgt.service.content;

import com.righthand.communal.page.PageResult;
import com.righthand.mgt.entity.MgtOnboardingTourEntity;
import com.righthand.mgt.repository.MgtOnboardingTourRepository;
import com.righthand.mgt.service.MgtPaging;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import com.righthand.support.text.TextValidator;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class MgtOnboardingService {
    private static final int MAX_STEPS_JSON_LENGTH = 100000;

    private final MgtOnboardingTourRepository repository;
    private final Clock clock;

    public MgtOnboardingService(MgtOnboardingTourRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<TourView> list(int page, int size) {
        Page<MgtOnboardingTourEntity> result = repository.findAll(MgtPaging.validate(page, size));
        return new PageResult<>(result.getContent().stream().map(MgtOnboardingService::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<TourView> listEnabled() {
        return repository.findAll().stream()
                .filter(MgtOnboardingTourEntity::isEnabled)
                .sorted(Comparator.comparingInt(MgtOnboardingTourEntity::getSortOrder)
                        .thenComparing(MgtOnboardingTourEntity::getId))
                .map(MgtOnboardingService::toView)
                .toList();
    }

    @Transactional
    public TourView create(TourCommand command) {
        String code = validateCode(command.code());
        if (repository.existsByCode(code)) {
            throw new ConflictException("MGT_ONBOARDING_TOUR_EXISTS", "Onboarding tour code already exists.");
        }
        validate(command);
        return toView(repository.save(new MgtOnboardingTourEntity(
                code, command.title().trim(), trimToNull(command.description()), command.stepsJson(),
                command.enabled(), command.sortOrder(), clock.instant())));
    }

    @Transactional
    public TourView update(long id, TourCommand command) {
        MgtOnboardingTourEntity entity = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("MGT_ONBOARDING_TOUR_NOT_FOUND", "Onboarding tour was not found."));
        if (!entity.getCode().equals(validateCode(command.code()))) {
            throw new ValidationException("INVALID_ONBOARDING_TOUR_CODE", "Onboarding tour code cannot be changed.");
        }
        validate(command);
        entity.update(command.title().trim(), trimToNull(command.description()), command.stepsJson(),
                command.enabled(), command.sortOrder(), clock.instant());
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new NotFoundException("MGT_ONBOARDING_TOUR_NOT_FOUND", "Onboarding tour was not found.");
        }
        repository.deleteById(id);
    }

    private static String validateCode(String code) {
        if (!StringUtils.hasText(code) || code.trim().length() > 64) {
            throw new ValidationException("INVALID_ONBOARDING_TOUR_CODE", "Onboarding tour code must be 1 to 64 characters.");
        }
        return code.trim();
    }

    private static void validate(TourCommand command) {
        if (!StringUtils.hasText(command.title()) || command.title().trim().length() > 200) {
            throw new ValidationException("INVALID_ONBOARDING_TOUR_TITLE", "Onboarding tour title must be 1 to 200 characters.");
        }
        if (command.description() != null && command.description().trim().length() > 500) {
            throw new ValidationException("INVALID_ONBOARDING_TOUR_DESCRIPTION", "Description must be at most 500 characters.");
        }
        if (!StringUtils.hasText(command.stepsJson()) || command.stepsJson().length() > MAX_STEPS_JSON_LENGTH) {
            throw new ValidationException("INVALID_ONBOARDING_STEPS", "Onboarding steps JSON is required and must be at most 100000 characters.");
        }
    }

    private static String trimToNull(String value) {
        return TextValidator.trimToNull(value);
    }

    private static TourView toView(MgtOnboardingTourEntity entity) {
        return new TourView(entity.getId(), entity.getCode(), entity.getTitle(), entity.getDescription(),
                entity.getStepsJson(), entity.isEnabled(), entity.getSortOrder(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }

    public record TourCommand(String code, String title, String description, String stepsJson, boolean enabled, int sortOrder) {
    }

    public record TourView(
            Long id, String code, String title, String description, String stepsJson, boolean enabled,
            int sortOrder, Instant createdAt, Instant updatedAt) {
    }
}
