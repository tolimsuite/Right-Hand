package com.righthand.mgt.service.content;

import com.righthand.communal.page.PageResult;
import com.righthand.mgt.entity.MgtBannerEntity;
import com.righthand.mgt.repository.MgtBannerRepository;
import com.righthand.mgt.service.MgtPaging;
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
public class MgtBannerService {
    private final MgtBannerRepository repository;
    private final Clock clock;

    public MgtBannerService(MgtBannerRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<BannerView> list(int page, int size) {
        Page<MgtBannerEntity> result = repository.findAll(MgtPaging.validate(page, size));
        return new PageResult<>(result.getContent().stream().map(MgtBannerService::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<BannerView> listActive() {
        Instant now = clock.instant();
        return repository.findByEnabledTrueOrderBySortOrderAscIdAsc().stream()
                .filter(banner -> (banner.getStartsAt() == null || !banner.getStartsAt().isAfter(now))
                        && (banner.getEndsAt() == null || banner.getEndsAt().isAfter(now)))
                .map(MgtBannerService::toView)
                .toList();
    }

    @Transactional
    public BannerView create(BannerCommand command) {
        validate(command);
        Instant now = clock.instant();
        return toView(repository.save(new MgtBannerEntity(
                command.title().trim(), command.imageUrl().trim(), trimToNull(command.linkUrl()),
                command.sortOrder(), command.enabled(), command.startsAt(), command.endsAt(), now)));
    }

    @Transactional
    public BannerView update(long id, BannerCommand command) {
        MgtBannerEntity entity = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("MGT_BANNER_NOT_FOUND", "Banner was not found."));
        validate(command);
        entity.update(command.title().trim(), command.imageUrl().trim(), trimToNull(command.linkUrl()),
                command.sortOrder(), command.enabled(), command.startsAt(), command.endsAt(), clock.instant());
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new NotFoundException("MGT_BANNER_NOT_FOUND", "Banner was not found.");
        }
        repository.deleteById(id);
    }

    private static void validate(BannerCommand command) {
        if (!StringUtils.hasText(command.title()) || command.title().trim().length() > 200) {
            throw new ValidationException("INVALID_BANNER_TITLE", "Banner title must be 1 to 200 characters.");
        }
        if (!StringUtils.hasText(command.imageUrl()) || command.imageUrl().trim().length() > 1024) {
            throw new ValidationException("INVALID_BANNER_IMAGE_URL", "Banner imageUrl must be 1 to 1024 characters.");
        }
        if (command.linkUrl() != null && command.linkUrl().trim().length() > 1024) {
            throw new ValidationException("INVALID_BANNER_LINK_URL", "Banner linkUrl must be at most 1024 characters.");
        }
        if (command.startsAt() != null && command.endsAt() != null && !command.endsAt().isAfter(command.startsAt())) {
            throw new ValidationException("INVALID_BANNER_WINDOW", "Banner endsAt must be after startsAt.");
        }
    }

    private static String trimToNull(String value) {
        return TextValidator.trimToNull(value);
    }

    private static BannerView toView(MgtBannerEntity entity) {
        return new BannerView(entity.getId(), entity.getTitle(), entity.getImageUrl(), entity.getLinkUrl(),
                entity.getSortOrder(), entity.isEnabled(), entity.getStartsAt(), entity.getEndsAt(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }

    public record BannerCommand(
            String title, String imageUrl, String linkUrl, int sortOrder, boolean enabled,
            Instant startsAt, Instant endsAt) {
    }

    public record BannerView(
            Long id, String title, String imageUrl, String linkUrl, int sortOrder, boolean enabled,
            Instant startsAt, Instant endsAt, Instant createdAt, Instant updatedAt) {
    }
}
