package com.righthand.mgt.service.content;

import com.righthand.communal.page.PageResult;
import com.righthand.mgt.entity.MgtSeoPageEntity;
import com.righthand.mgt.repository.MgtSeoPageRepository;
import com.righthand.mgt.service.MgtPaging;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import com.righthand.support.text.TextValidator;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class MgtSeoService {
    private final MgtSeoPageRepository repository;
    private final Clock clock;

    public MgtSeoService(MgtSeoPageRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<SeoPageView> list(int page, int size) {
        Page<MgtSeoPageEntity> result = repository.findAll(MgtPaging.validate(page, size));
        return new PageResult<>(result.getContent().stream().map(MgtSeoService::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<SeoPageView> listEnabled() {
        return repository.findByEnabledTrueOrderByPathAsc().stream().map(MgtSeoService::toView).toList();
    }

    @Transactional(readOnly = true)
    public SeoPageView getByPath(String path) {
        return toView(repository.findByPath(path)
                .orElseThrow(() -> new NotFoundException("MGT_SEO_PAGE_NOT_FOUND", "SEO page was not found.")));
    }

    @Transactional
    public SeoPageView create(SeoCommand command) {
        String path = validatePath(command.path());
        if (repository.existsByPath(path)) {
            throw new ConflictException("MGT_SEO_PAGE_EXISTS", "SEO page path already exists.");
        }
        validate(command);
        return toView(repository.save(new MgtSeoPageEntity(
                path, command.title().trim(), trimToNull(command.description()), trimToNull(command.keywords()),
                trimToNull(command.robots()), command.enabled(), clock.instant())));
    }

    @Transactional
    public SeoPageView update(long id, SeoCommand command) {
        MgtSeoPageEntity entity = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("MGT_SEO_PAGE_NOT_FOUND", "SEO page was not found."));
        if (!entity.getPath().equals(validatePath(command.path()))) {
            throw new ValidationException("INVALID_SEO_PAGE_PATH", "SEO page path cannot be changed.");
        }
        validate(command);
        entity.update(command.title().trim(), trimToNull(command.description()), trimToNull(command.keywords()),
                trimToNull(command.robots()), command.enabled(), clock.instant());
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new NotFoundException("MGT_SEO_PAGE_NOT_FOUND", "SEO page was not found.");
        }
        repository.deleteById(id);
    }

    private static String validatePath(String path) {
        if (!StringUtils.hasText(path) || path.trim().length() > 512) {
            throw new ValidationException("INVALID_SEO_PAGE_PATH", "SEO page path must be 1 to 512 characters.");
        }
        return path.trim();
    }

    private static void validate(SeoCommand command) {
        if (!StringUtils.hasText(command.title()) || command.title().trim().length() > 300) {
            throw new ValidationException("INVALID_SEO_PAGE_TITLE", "SEO page title must be 1 to 300 characters.");
        }
        if (command.description() != null && command.description().trim().length() > 1000) {
            throw new ValidationException("INVALID_SEO_PAGE_DESCRIPTION", "SEO description must be at most 1000 characters.");
        }
        if (command.keywords() != null && command.keywords().trim().length() > 500) {
            throw new ValidationException("INVALID_SEO_PAGE_KEYWORDS", "SEO keywords must be at most 500 characters.");
        }
        if (command.robots() != null && command.robots().trim().length() > 100) {
            throw new ValidationException("INVALID_SEO_PAGE_ROBOTS", "SEO robots must be at most 100 characters.");
        }
    }

    private static String trimToNull(String value) {
        return TextValidator.trimToNull(value);
    }

    private static SeoPageView toView(MgtSeoPageEntity entity) {
        return new SeoPageView(entity.getId(), entity.getPath(), entity.getTitle(), entity.getDescription(),
                entity.getKeywords(), entity.getRobots(), entity.isEnabled(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }

    public record SeoCommand(String path, String title, String description, String keywords, String robots, boolean enabled) {
    }

    public record SeoPageView(
            Long id, String path, String title, String description, String keywords, String robots,
            boolean enabled, Instant createdAt, Instant updatedAt) {
    }
}
