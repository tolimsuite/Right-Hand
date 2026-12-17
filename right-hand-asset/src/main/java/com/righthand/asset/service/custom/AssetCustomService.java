package com.righthand.asset.service.custom;

import com.righthand.asset.entity.asset.AssetEntity;
import com.righthand.asset.entity.custom.AssetCustomEntity;
import com.righthand.asset.repository.asset.AssetRepository;
import com.righthand.asset.repository.custom.AssetCustomRepository;
import com.righthand.asset.service.AssetPaging;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AssetCustomService {
    private static final Set<String> ASSET_TYPES = Set.of(
            "reference_character", "reference_scene", "reference_prop", "style", "pose", "expression", "effect");
    private static final List<CustomAssetTypeOption> TYPE_OPTIONS = List.of(
            new CustomAssetTypeOption("reference_character", "Character reference"),
            new CustomAssetTypeOption("reference_scene", "Scene reference"),
            new CustomAssetTypeOption("reference_prop", "Prop reference"),
            new CustomAssetTypeOption("style", "Style"),
            new CustomAssetTypeOption("pose", "Pose"),
            new CustomAssetTypeOption("expression", "Expression"),
            new CustomAssetTypeOption("effect", "Effect"));
    private static final Set<String> STATUSES = Set.of("ACTIVE", "DISABLED");

    private final AssetCustomRepository customRepository;
    private final AssetRepository assetRepository;
    private final Clock clock;

    public AssetCustomService(
            AssetCustomRepository customRepository, AssetRepository assetRepository, Clock clock) {
        this.customRepository = customRepository;
        this.assetRepository = assetRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<CustomAssetView> list(
            LocalPrincipal actor, int page, int size, String assetType, String keyword) {
        AssetPaging.validate(page, size);
        String type = StringUtils.hasText(assetType) ? validateType(assetType) : null;
        String search = StringUtils.hasText(keyword) ? keyword.trim() : null;
        Page<AssetCustomEntity> result = customRepository.search(
                actor.id(), type, search, PageRequest.of(page, size));
        return new PageResult<>(
                result.getContent().stream().map(AssetCustomService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public CustomAssetView get(long customAssetId, LocalPrincipal actor) {
        AssetCustomEntity entity = require(customAssetId);
        assertCanAccess(entity, actor);
        return toView(entity);
    }

    @Transactional
    public CustomAssetView create(LocalPrincipal actor, CreateCustomAssetCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_CUSTOM_ASSET", "Custom asset request is required.");
        }
        String assetType = validateType(command.assetType());
        String assetName = validateName(command.assetName());
        String personalityDesc = validateText(command.personalityDesc(), 8000, "personalityDesc");
        String promptText = validateText(command.promptText(), 8000, "promptText");
        String imageUrl = validateUrl(command.imageUrl());
        String remark = validateText(command.remark(), 500, "remark");
        Long linkedAssetId = command.assetId() == null ? null : requireOwnedAsset(command.assetId(), actor);
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();
        Instant now = clock.instant();
        AssetCustomEntity saved = customRepository.save(new AssetCustomEntity(
                actor.id(), assetType, assetName, personalityDesc, promptText, imageUrl,
                linkedAssetId, sortOrder, remark, now));
        return toView(saved);
    }

    @Transactional
    public CustomAssetView update(long customAssetId, LocalPrincipal actor, UpdateCustomAssetCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_CUSTOM_ASSET", "Custom asset update is required.");
        }
        AssetCustomEntity entity = require(customAssetId);
        assertCanAccess(entity, actor);
        String assetType = command.assetType() == null
                ? entity.getAssetType() : validateType(command.assetType());
        String assetName = command.assetName() == null
                ? entity.getAssetName() : validateName(command.assetName());
        String personalityDesc = command.personalityDesc() == null
                ? entity.getPersonalityDesc()
                : validateText(command.personalityDesc(), 8000, "personalityDesc");
        String promptText = command.promptText() == null
                ? entity.getPromptText()
                : validateText(command.promptText(), 8000, "promptText");
        String imageUrl = command.imageUrl() == null
                ? entity.getImageUrl() : validateUrl(command.imageUrl());
        Long linkedAssetId = entity.getAssetId();
        if (Boolean.TRUE.equals(command.clearAssetId())) {
            linkedAssetId = null;
        } else if (command.assetId() != null) {
            linkedAssetId = requireOwnedAsset(command.assetId(), actor);
        }
        String status = command.status() == null
                ? entity.getStatus()
                : validateStatus(command.status());
        String remark = command.remark() == null
                ? entity.getRemark() : validateText(command.remark(), 500, "remark");
        entity.update(
                assetType,
                assetName,
                personalityDesc,
                promptText,
                imageUrl,
                linkedAssetId,
                command.sortOrder(),
                status,
                remark,
                clock.instant());
        return toView(entity);
    }

    @Transactional
    public void delete(long customAssetId, LocalPrincipal actor) {
        AssetCustomEntity entity = require(customAssetId);
        assertCanAccess(entity, actor);
        entity.markDeleted(clock.instant());
    }

    public List<CustomAssetTypeOption> types() {
        return TYPE_OPTIONS;
    }

    private AssetCustomEntity require(long customAssetId) {
        return customRepository.findByIdAndDeletedAtIsNull(customAssetId)
                .orElseThrow(() -> new NotFoundException(
                        "CUSTOM_ASSET_NOT_FOUND", "Custom asset was not found."));
    }

    private static void assertCanAccess(AssetCustomEntity entity, LocalPrincipal actor) {
        if (!actor.isMgt() && entity.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "CUSTOM_ASSET_ACCESS_DENIED", "You do not have access to this custom asset.");
        }
    }

    private Long requireOwnedAsset(long assetId, LocalPrincipal actor) {
        AssetEntity asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new NotFoundException("ASSET_NOT_FOUND", "Asset was not found."));
        if (asset.isDeleted()) {
            throw new NotFoundException("ASSET_NOT_FOUND", "Asset was not found.");
        }
        if (!actor.isMgt() && asset.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException("ASSET_ACCESS_DENIED", "You do not have access to this asset.");
        }
        return assetId;
    }

    private static String validateType(String value) {
        if (!StringUtils.hasText(value) || !ASSET_TYPES.contains(value.trim())) {
            throw new ValidationException("INVALID_CUSTOM_ASSET_TYPE", "Custom asset type is not supported.");
        }
        return value.trim();
    }

    private static String validateName(String value) {
        if (!StringUtils.hasText(value) || value.trim().length() > 128) {
            throw new ValidationException(
                    "INVALID_CUSTOM_ASSET_NAME", "Custom asset name must be 1 to 128 characters.");
        }
        return value.trim();
    }

    private static String validateText(String value, int maxLength, String field) {
        if (value != null && value.length() > maxLength) {
            throw new ValidationException(
                    "INVALID_CUSTOM_ASSET_FIELD",
                    "Custom asset " + field + " must not exceed " + maxLength + " characters.");
        }
        return value;
    }

    private static String validateUrl(String value) {
        if (value != null && value.length() > 1024) {
            throw new ValidationException(
                    "INVALID_CUSTOM_ASSET_IMAGE_URL", "Custom asset imageUrl must not exceed 1024 characters.");
        }
        return value;
    }

    private static String validateStatus(String value) {
        String status = value.trim().toUpperCase(java.util.Locale.ROOT);
        if (!STATUSES.contains(status)) {
            throw new ValidationException(
                    "INVALID_CUSTOM_ASSET_STATUS", "Custom asset status must be ACTIVE or DISABLED.");
        }
        return status;
    }

    private static CustomAssetView toView(AssetCustomEntity entity) {
        return new CustomAssetView(
                entity.getId(),
                entity.getOwnerUserId(),
                entity.getAssetType(),
                entity.getAssetName(),
                entity.getPersonalityDesc(),
                entity.getPromptText(),
                entity.getImageUrl(),
                entity.getAssetId(),
                entity.getSourceType(),
                entity.getSortOrder(),
                entity.getStatus(),
                entity.getRemark(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    public record CreateCustomAssetCommand(
            String assetType,
            String assetName,
            String personalityDesc,
            String promptText,
            String imageUrl,
            Long assetId,
            String remark,
            Integer sortOrder) {
    }

    public record UpdateCustomAssetCommand(
            String assetType,
            String assetName,
            String personalityDesc,
            String promptText,
            String imageUrl,
            Long assetId,
            Boolean clearAssetId,
            Integer sortOrder,
            String status,
            String remark) {
    }

    public record CustomAssetView(
            long id,
            long ownerUserId,
            String assetType,
            String assetName,
            String personalityDesc,
            String promptText,
            String imageUrl,
            Long assetId,
            String sourceType,
            int sortOrder,
            String status,
            String remark,
            java.time.Instant createdAt,
            java.time.Instant updatedAt) {
    }

    public record CustomAssetTypeOption(String code, String name) {
    }
}
