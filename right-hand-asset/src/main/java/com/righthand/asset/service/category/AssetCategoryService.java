package com.righthand.asset.service.category;

import com.righthand.asset.entity.category.AssetCategoryEntity;
import com.righthand.asset.repository.asset.AssetRepository;
import com.righthand.asset.repository.category.AssetCategoryRepository;
import com.righthand.asset.service.AssetPaging;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import com.righthand.support.text.TextValidator;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AssetCategoryService {
    private static final long SYSTEM_OWNER_ID = 0L;
    private static final String TYPE_ASSET = "ASSET";
    private static final String TYPE_STYLE = "STYLE";
    private static final Pattern CODE = Pattern.compile("[a-z0-9][a-z0-9_-]{0,63}");

    private final AssetCategoryRepository categoryRepository;
    private final AssetRepository assetRepository;
    private final Clock clock;

    public AssetCategoryService(
            AssetCategoryRepository categoryRepository,
            AssetRepository assetRepository,
            Clock clock) {
        this.categoryRepository = categoryRepository;
        this.assetRepository = assetRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<AssetCategoryView> listCategories(
            LocalPrincipal actor, int page, int size, String categoryType, Long parentId, String keyword) {
        AssetPaging.validate(page, size);
        String type = normalizeOptionalType(categoryType);
        String search = trimToNull(keyword);
        Page<AssetCategoryEntity> result = categoryRepository.search(
                type,
                accessibleOwnerIds(actor),
                parentId,
                search,
                PageRequest.of(page, size));
        List<AssetCategoryView> items = result.getContent().stream()
                .map(category -> toView(category, actor))
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<AssetCategoryNode> tree(LocalPrincipal actor, String categoryType) {
        String type = normalizeOptionalType(categoryType);
        List<AssetCategoryEntity> all = type == null
                ? categoryRepository.findByOwnerUserIdInOrderBySortOrderAscIdAsc(accessibleOwnerIds(actor))
                : categoryRepository.findByCategoryTypeAndOwnerUserIdInOrderBySortOrderAscIdAsc(
                        type, accessibleOwnerIds(actor));
        Map<Long, AssetCategoryNode> nodes = new LinkedHashMap<>();
        for (AssetCategoryEntity category : all) {
            nodes.put(category.getId(), new AssetCategoryNode(
                    category.getId(),
                    category.getOwnerUserId(),
                    category.getParentId(),
                    category.getCategoryType(),
                    category.getCode(),
                    category.getName(),
                    category.getSortOrder(),
                    assetCount(category.getId(), actor),
                    new ArrayList<>()));
        }
        List<AssetCategoryNode> roots = new ArrayList<>();
        for (AssetCategoryNode node : nodes.values()) {
            AssetCategoryNode parent = node.parentId() == null ? null : nodes.get(node.parentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.children().add(node);
            }
        }
        return roots;
    }

    @Transactional(readOnly = true)
    public AssetCategoryView getCategory(long categoryId, LocalPrincipal actor) {
        return toView(requireAccessible(categoryId, actor), actor);
    }

    @Transactional
    public AssetCategoryView createCategory(LocalPrincipal actor, CreateCategoryCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_ASSET_CATEGORY", "Asset category request is required.");
        }
        String type = normalizeType(command.categoryType() == null ? TYPE_ASSET : command.categoryType());
        String name = validateName(command.name());
        boolean system = Boolean.TRUE.equals(command.system());
        if (system && !actor.isMgt() && !actor.hasPermission("asset:manage")) {
            throw new ForbiddenException(
                    "ASSET_CATEGORY_ACCESS_DENIED", "Only managers can create system asset categories.");
        }
        long ownerUserId = system ? SYSTEM_OWNER_ID : actor.id();
        Long parentId = command.parentId();
        if (parentId != null && parentId == 0L) {
            parentId = null;
        }
        if (parentId != null) {
            AssetCategoryEntity parent = requireAccessible(parentId, actor);
            if (!type.equals(parent.getCategoryType())) {
                throw new ValidationException(
                        "ASSET_CATEGORY_PARENT_TYPE_MISMATCH", "Parent category type does not match.");
            }
        }
        String code = command.code() == null || !StringUtils.hasText(command.code())
                ? generateCode(name)
                : normalizeCode(command.code());
        if (categoryRepository.findByOwnerUserIdAndCategoryTypeAndCode(ownerUserId, type, code).isPresent()) {
            throw new ConflictException(
                    "ASSET_CATEGORY_CODE_EXISTS", "An asset category with this code already exists.");
        }
        int sortOrder = command.sortOrder() == null ? 0 : command.sortOrder();
        Instant now = clock.instant();
        AssetCategoryEntity saved = categoryRepository.save(new AssetCategoryEntity(
                ownerUserId, parentId, type, code, name, sortOrder, now));
        return toView(saved, actor);
    }

    @Transactional
    public AssetCategoryView updateCategory(long categoryId, LocalPrincipal actor, UpdateCategoryCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_ASSET_CATEGORY", "Asset category update is required.");
        }
        AssetCategoryEntity category = requireAccessible(categoryId, actor);
        assertCanManage(category, actor);
        Instant now = clock.instant();
        if (command.name() != null) {
            category.rename(validateName(command.name()), now);
        }
        if (command.code() != null) {
            String code = normalizeCode(command.code());
            if (categoryRepository
                    .findByOwnerUserIdAndCategoryTypeAndCodeAndIdNot(
                            category.getOwnerUserId(), category.getCategoryType(), code, categoryId)
                    .isPresent()) {
                throw new ConflictException(
                        "ASSET_CATEGORY_CODE_EXISTS", "An asset category with this code already exists.");
            }
            category.changeCode(code, now);
        }
        if (command.parentId() != null) {
            Long parentId = command.parentId() == 0L ? null : command.parentId();
            if (parentId != null) {
                if (parentId == categoryId) {
                    throw new ValidationException(
                            "ASSET_CATEGORY_CYCLE", "An asset category cannot be its own parent.");
                }
                AssetCategoryEntity parent = requireAccessible(parentId, actor);
                if (!category.getCategoryType().equals(parent.getCategoryType())) {
                    throw new ValidationException(
                            "ASSET_CATEGORY_PARENT_TYPE_MISMATCH", "Parent category type does not match.");
                }
                assertNoCycle(categoryId, parent);
            }
            category.moveTo(parentId, now);
        }
        if (command.sortOrder() != null) {
            category.reorder(command.sortOrder(), now);
        }
        return toView(category, actor);
    }

    @Transactional
    public void deleteCategory(long categoryId, LocalPrincipal actor) {
        AssetCategoryEntity category = requireAccessible(categoryId, actor);
        assertCanManage(category, actor);
        if (categoryRepository.countByParentId(categoryId) > 0) {
            throw new ConflictException(
                    "ASSET_CATEGORY_HAS_CHILDREN", "Asset category still has child categories.");
        }
        if (assetRepository.countByCategoryId(categoryId) > 0) {
            throw new ConflictException("ASSET_CATEGORY_IN_USE", "Asset category is in use by assets.");
        }
        categoryRepository.delete(category);
    }

    @Transactional(readOnly = true)
    public List<StyleCategoryOption> styleCategoryOptions(LocalPrincipal actor) {
        List<AssetCategoryEntity> styles = categoryRepository
                .findByCategoryTypeAndOwnerUserIdInOrderBySortOrderAscIdAsc(TYPE_STYLE, accessibleOwnerIds(actor));
        List<StyleCategoryOption> options = new ArrayList<>();
        options.add(new StyleCategoryOption("all", "All"));
        for (AssetCategoryEntity style : styles) {
            options.add(new StyleCategoryOption(style.getCode(), style.getName()));
        }
        return options;
    }

    private void assertNoCycle(long categoryId, AssetCategoryEntity parent) {
        AssetCategoryEntity cursor = parent;
        while (cursor != null) {
            if (cursor.getId() == categoryId) {
                throw new ValidationException(
                        "ASSET_CATEGORY_CYCLE", "Asset category hierarchy must not contain a cycle.");
            }
            cursor = cursor.getParentId() == null
                    ? null
                    : categoryRepository.findById(cursor.getParentId()).orElse(null);
        }
    }

    private AssetCategoryEntity requireAccessible(long categoryId, LocalPrincipal actor) {
        AssetCategoryEntity category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSET_CATEGORY_NOT_FOUND", "Asset category was not found."));
        if (category.getOwnerUserId() != SYSTEM_OWNER_ID
                && category.getOwnerUserId() != actor.id()
                && !actor.isMgt()) {
            throw new ForbiddenException(
                    "ASSET_CATEGORY_ACCESS_DENIED", "You do not have access to this asset category.");
        }
        return category;
    }

    private static void assertCanManage(AssetCategoryEntity category, LocalPrincipal actor) {
        if (!actor.isMgt()
                && !actor.hasPermission("asset:manage")
                && category.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "ASSET_CATEGORY_ACCESS_DENIED", "You do not have access to modify this asset category.");
        }
    }

    private AssetCategoryView toView(AssetCategoryEntity category, LocalPrincipal actor) {
        return new AssetCategoryView(
                category.getId(),
                category.getOwnerUserId(),
                category.getParentId(),
                category.getCategoryType(),
                category.getCode(),
                category.getName(),
                category.getSortOrder(),
                assetCount(category.getId(), actor),
                category.getCreatedAt(),
                category.getUpdatedAt());
    }

    private long assetCount(long categoryId, LocalPrincipal actor) {
        return assetRepository.countByCategoryIdAndOwnerUserIdAndDeletedAtIsNull(categoryId, actor.id());
    }

    private List<Long> accessibleOwnerIds(LocalPrincipal actor) {
        return List.of(SYSTEM_OWNER_ID, actor.id());
    }

    private static String validateName(String value) {
        if (value == null) {
            throw new ValidationException("INVALID_ASSET_CATEGORY_NAME", "Asset category name is required.");
        }
        String name = value.trim();
        if (name.isEmpty() || name.length() > 128) {
            throw new ValidationException(
                    "INVALID_ASSET_CATEGORY_NAME", "Asset category name must be 1 to 128 characters.");
        }
        return name;
    }

    private static String normalizeCode(String value) {
        String code = value.trim().toLowerCase(Locale.ROOT);
        if (!CODE.matcher(code).matches()) {
            throw new ValidationException(
                    "INVALID_ASSET_CATEGORY_CODE",
                    "Asset category code must use lowercase letters, digits, underscores or hyphens.");
        }
        return code;
    }

    private static String generateCode(String name) {
        String slug = name.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (slug.length() > 48) {
            slug = slug.substring(0, 48).replaceAll("_+$", "");
        }
        if (!slug.isEmpty() && Character.isLetterOrDigit(slug.charAt(0))) {
            return slug;
        }
        return "category_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static String normalizeType(String value) {
        String type = value.trim().toUpperCase(Locale.ROOT);
        if (!TYPE_ASSET.equals(type) && !TYPE_STYLE.equals(type)) {
            throw new ValidationException(
                    "INVALID_ASSET_CATEGORY_TYPE", "Asset category type must be ASSET or STYLE.");
        }
        return type;
    }

    private static String normalizeOptionalType(String value) {
        return StringUtils.hasText(value) ? normalizeType(value) : null;
    }

    private static String trimToNull(String value) {
        return TextValidator.trimToNull(value);
    }

    public record CreateCategoryCommand(
            Long parentId,
            String categoryType,
            String code,
            String name,
            Integer sortOrder,
            Boolean system) {
    }

    public record UpdateCategoryCommand(Long parentId, String code, String name, Integer sortOrder) {
    }

    public record AssetCategoryView(
            long id,
            long ownerUserId,
            Long parentId,
            String categoryType,
            String code,
            String name,
            int sortOrder,
            long assetCount,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record AssetCategoryNode(
            long id,
            long ownerUserId,
            Long parentId,
            String categoryType,
            String code,
            String name,
            int sortOrder,
            long assetCount,
            List<AssetCategoryNode> children) {
    }

    public record StyleCategoryOption(String code, String name) {
    }
}
