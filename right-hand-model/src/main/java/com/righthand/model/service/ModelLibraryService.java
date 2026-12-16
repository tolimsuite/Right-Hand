package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.identity.service.IdentityService;
import com.righthand.model.infrastructure.persistence.ModelLibraryCategoryEntity;
import com.righthand.model.infrastructure.persistence.ModelLibraryCategoryRepository;
import com.righthand.model.infrastructure.persistence.ModelLibraryItemEntity;
import com.righthand.model.infrastructure.persistence.ModelLibraryItemRepository;
import com.righthand.model.infrastructure.persistence.ModelLibraryUsageEntity;
import com.righthand.model.infrastructure.persistence.ModelLibraryUsageRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ModelLibraryService {
    private static final Set<String> CATEGORY_STATUSES = Set.of("ACTIVE", "DISABLED", "DELETED");
    private static final Set<String> ITEM_STATUSES = Set.of("DRAFT", "PUBLISHED", "DISABLED", "DELETED");

    private final ModelLibraryCategoryRepository categoryRepository;
    private final ModelLibraryItemRepository itemRepository;
    private final ModelLibraryUsageRepository usageRepository;
    private final IdentityService identityService;
    private final Clock clock;

    public ModelLibraryService(
            ModelLibraryCategoryRepository categoryRepository,
            ModelLibraryItemRepository itemRepository,
            ModelLibraryUsageRepository usageRepository,
            IdentityService identityService,
            Clock clock) {
        this.categoryRepository = categoryRepository;
        this.itemRepository = itemRepository;
        this.usageRepository = usageRepository;
        this.identityService = identityService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<CategoryView> listCategories(String status, int page, int size) {
        PageRequest pageRequest = ModelPaging.of(page, size);
        Page<ModelLibraryCategoryEntity> result = StringUtils.hasText(status)
                ? categoryRepository.findByStatusOrderBySortOrderAscIdAsc(status.trim(), pageRequest)
                : categoryRepository.findAllByOrderBySortOrderAscIdAsc(pageRequest);
        return new PageResult<>(result.stream().map(this::toCategoryView).toList(), page, size, result.getTotalElements());
    }

    @Transactional
    public CategoryView createCategory(SaveCategoryCommand command) {
        Instant now = clock.instant();
        ModelLibraryCategoryEntity category = new ModelLibraryCategoryEntity();
        category.setName(requireText(command.name(), "INVALID_CATEGORY_NAME", "name is required."));
        category.setStatus(requireStatus(command.status(), "ACTIVE", CATEGORY_STATUSES, "INVALID_CATEGORY_STATUS"));
        category.setSortOrder(command.sortOrder() == null ? 0 : command.sortOrder());
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        return toCategoryView(categoryRepository.save(category));
    }

    @Transactional
    public CategoryView updateCategory(long categoryId, SaveCategoryCommand command) {
        ModelLibraryCategoryEntity category = requireCategory(categoryId);
        if ("DELETED".equals(category.getStatus())) {
            throw new ConflictException("MODEL_LIBRARY_CATEGORY_DELETED", "The category has been deleted.");
        }
        category.setName(requireText(command.name(), "INVALID_CATEGORY_NAME", "name is required."));
        category.setStatus(requireStatus(command.status(), category.getStatus(), CATEGORY_STATUSES, "INVALID_CATEGORY_STATUS"));
        category.setSortOrder(command.sortOrder() == null ? category.getSortOrder() : command.sortOrder());
        category.setUpdatedAt(clock.instant());
        return toCategoryView(categoryRepository.save(category));
    }

    @Transactional
    public void deleteCategory(long categoryId) {
        ModelLibraryCategoryEntity category = requireCategory(categoryId);
        if (itemRepository.countByCategoryId(categoryId) > 0) {
            throw new ConflictException("MODEL_LIBRARY_CATEGORY_IN_USE", "The category still contains library items.");
        }
        categoryRepository.delete(category);
    }

    @Transactional(readOnly = true)
    public PageResult<ItemView> listItems(ItemQuery query) {
        PageRequest pageRequest = ModelPaging.of(query.page(), query.size());
        Page<ModelLibraryItemEntity> result = itemRepository.findAll(itemSpecification(query), pageRequest);
        return new PageResult<>(result.stream().map(this::toItemView).toList(), query.page(), query.size(), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ItemView getItem(long itemId) {
        return toItemView(requireItem(itemId));
    }

    @Transactional(readOnly = true)
    public ItemView previewItem(long itemId) {
        ModelLibraryItemEntity item = requireItem(itemId);
        if ("DELETED".equals(item.getStatus())) {
            throw new NotFoundException("MODEL_LIBRARY_ITEM_NOT_FOUND", "Model library item was not found.");
        }
        return toItemView(item);
    }

    @Transactional
    public ItemView createItem(SaveItemCommand command) {
        String modelId = requireText(command.modelId(), "INVALID_LIBRARY_MODEL_ID", "modelId is required.");
        long categoryId = command.categoryId() == null ? -1 : command.categoryId();
        requireCategory(categoryId);
        int versionNo = command.versionNo() == null
                ? itemRepository.findByModelIdOrderByVersionNoDesc(modelId).stream().findFirst().map(item -> item.getVersionNo() + 1).orElse(1)
                : command.versionNo();
        if (itemRepository.existsByModelIdAndVersionNo(modelId, versionNo)) {
            throw new ConflictException("MODEL_LIBRARY_VERSION_CONFLICT", "This library model version already exists.");
        }
        Instant now = clock.instant();
        ModelLibraryItemEntity item = new ModelLibraryItemEntity();
        item.setModelId(modelId);
        item.setVersionNo(versionNo);
        item.setName(requireText(command.name(), "INVALID_LIBRARY_ITEM_NAME", "name is required."));
        item.setCategoryId(categoryId);
        item.setTags(normalize(command.tags()));
        item.setStatus(requireStatus(command.status(), "DRAFT", ITEM_STATUSES, "INVALID_LIBRARY_ITEM_STATUS"));
        item.setStoragePath(requireText(command.storagePath(), "INVALID_LIBRARY_STORAGE_PATH", "storagePath is required."));
        item.setThumbnailPath(normalize(command.thumbnailPath()));
        item.setFileSize(command.fileSize() == null ? 0L : command.fileSize());
        item.setContentHash(requireText(command.contentHash(), "INVALID_LIBRARY_CONTENT_HASH", "contentHash is required."));
        item.setMetadataJson(normalize(command.metadataJson()));
        item.setRevision(1);
        item.setCreatedAt(now);
        item.setUpdatedAt(now);
        return toItemView(itemRepository.save(item));
    }

    @Transactional
    public ItemView updateItem(long itemId, SaveItemCommand command) {
        ModelLibraryItemEntity item = requireItem(itemId);
        if ("DELETED".equals(item.getStatus())) {
            throw new ConflictException("MODEL_LIBRARY_ITEM_DELETED", "The library item has been deleted.");
        }
        int requestedRevision = command.revision() == null ? -1 : command.revision();
        if (item.getRevision() != requestedRevision) {
            throw new ConflictException("MODEL_LIBRARY_REVISION_CONFLICT", "The library item was updated by another request.");
        }
        requireCategory(command.categoryId() == null ? -1 : command.categoryId());
        item.setName(requireText(command.name(), "INVALID_LIBRARY_ITEM_NAME", "name is required."));
        item.setCategoryId(command.categoryId());
        item.setTags(normalize(command.tags()));
        item.setStatus(requireStatus(command.status(), item.getStatus(), ITEM_STATUSES, "INVALID_LIBRARY_ITEM_STATUS"));
        item.setStoragePath(requireText(command.storagePath(), "INVALID_LIBRARY_STORAGE_PATH", "storagePath is required."));
        item.setThumbnailPath(normalize(command.thumbnailPath()));
        item.setFileSize(command.fileSize() == null ? item.getFileSize() : command.fileSize());
        item.setContentHash(requireText(command.contentHash(), "INVALID_LIBRARY_CONTENT_HASH", "contentHash is required."));
        item.setMetadataJson(normalize(command.metadataJson()));
        item.setRevision(item.getRevision() + 1);
        item.setUpdatedAt(clock.instant());
        return toItemView(itemRepository.save(item));
    }

    @Transactional
    public ItemView removeItem(long itemId, int revision) {
        ModelLibraryItemEntity item = requireItem(itemId);
        if (item.getRevision() != revision) {
            throw new ConflictException("MODEL_LIBRARY_REVISION_CONFLICT", "The library item was updated by another request.");
        }
        item.setStatus("DELETED");
        item.setRevision(item.getRevision() + 1);
        item.setUpdatedAt(clock.instant());
        return toItemView(itemRepository.save(item));
    }

    @Transactional(readOnly = true)
    public PageResult<CategoryView> listUserCategories(int page, int size) {
        return listCategories("ACTIVE", page, size);
    }

    @Transactional(readOnly = true)
    public PageResult<ItemView> listUserItems(ItemQuery query) {
        ItemQuery published = new ItemQuery(query.keyword(), query.categoryId(), "PUBLISHED", query.page(), query.size());
        return listItems(published);
    }

    @Transactional(readOnly = true)
    public ItemView previewUserItem(long itemId) {
        ModelLibraryItemEntity item = requireItem(itemId);
        if (!"PUBLISHED".equals(item.getStatus())) {
            throw new NotFoundException("MODEL_LIBRARY_ITEM_NOT_FOUND", "Model library item was not found.");
        }
        return toItemView(item);
    }

    @Transactional
    public LibraryUseView use(UseCommand command) {
        LocalPrincipal principal = identityService.currentPrincipal();
        if (command.workspaceId() == null || command.workspaceId() <= 0) {
            throw new ValidationException("INVALID_WORKSPACE_ID", "workspaceId must be positive.");
        }
        String operationId = requireText(command.operationId(), "INVALID_OPERATION_ID", "operationId is required.");
        ModelLibraryItemEntity item = requireItem(command.itemId());
        if (!"PUBLISHED".equals(item.getStatus())) {
            throw new NotFoundException("MODEL_LIBRARY_ITEM_NOT_FOUND", "Model library item was not found.");
        }
        if (StringUtils.hasText(command.contentHash()) && !item.getContentHash().equals(command.contentHash().trim())) {
            throw new ConflictException("MODEL_LIBRARY_CONTENT_HASH_MISMATCH", "contentHash does not match the library item.");
        }
        boolean alreadyUsed = usageRepository.existsByItemIdAndUserIdAndOperationId(item.getId(), principal.id(), operationId);
        Instant now = clock.instant();
        if (!alreadyUsed) {
            ModelLibraryUsageEntity usage = new ModelLibraryUsageEntity();
            usage.setItemId(item.getId());
            usage.setUserId(principal.id());
            usage.setWorkspaceId(command.workspaceId());
            usage.setOperationId(operationId);
            usage.setCreatedAt(now);
            usageRepository.save(usage);
        }
        return new LibraryUseView(item.getId(), command.workspaceId(), operationId, alreadyUsed, now);
    }

    @Transactional(readOnly = true)
    public List<LibraryResourceView> readResources(ResourceQuery query) {
        LocalPrincipal principal = identityService.currentPrincipal();
        if (query.workspaceId() == null || query.workspaceId() <= 0) {
            throw new ValidationException("INVALID_WORKSPACE_ID", "workspaceId must be positive.");
        }
        if (query.resourceIds() == null || query.resourceIds().isEmpty()) {
            throw new ValidationException("INVALID_RESOURCE_IDS", "resourceIds must not be empty.");
        }
        List<Long> resourceIds = new ArrayList<>(new LinkedHashSet<>(query.resourceIds()));
        List<ModelLibraryItemEntity> items = itemRepository.findByIdIn(resourceIds);
        if (items.size() != resourceIds.size()) {
            throw new NotFoundException("MODEL_LIBRARY_ITEM_NOT_FOUND", "Model library item was not found.");
        }
        List<LibraryResourceView> resources = new ArrayList<>();
        for (ModelLibraryItemEntity item : items) {
            if (!"PUBLISHED".equals(item.getStatus())) {
                throw new NotFoundException("MODEL_LIBRARY_ITEM_NOT_FOUND", "Model library item was not found.");
            }
            if (!usageRepository.existsByItemIdAndUserIdAndWorkspaceId(item.getId(), principal.id(), query.workspaceId())) {
                throw new ForbiddenException("MODEL_LIBRARY_RESOURCE_NOT_USED",
                        "Use the library item in the workspace before reading its resources.");
            }
            resources.add(new LibraryResourceView(item.getId(), item.getName(), item.getStoragePath(),
                    item.getThumbnailPath(), item.getContentHash(), item.getFileSize(), item.getMetadataJson()));
        }
        return resources;
    }

    private Specification<ModelLibraryItemEntity> itemSpecification(ItemQuery query) {
        Specification<ModelLibraryItemEntity> spec = (root, criteriaQuery, cb) -> cb.conjunction();
        if (StringUtils.hasText(query.keyword())) {
            String pattern = "%" + query.keyword().trim().toLowerCase() + "%";
            spec = spec.and((root, criteriaQuery, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern),
                    cb.like(cb.lower(root.get("tags")), pattern),
                    cb.like(cb.lower(root.get("modelId")), pattern)));
        }
        if (query.categoryId() != null) {
            spec = spec.and((root, criteriaQuery, cb) -> cb.equal(root.get("categoryId"), query.categoryId()));
        }
        if (StringUtils.hasText(query.status())) {
            spec = spec.and((root, criteriaQuery, cb) -> cb.equal(root.get("status"), query.status().trim()));
        }
        return spec;
    }

    private ModelLibraryCategoryEntity requireCategory(long categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException("MODEL_LIBRARY_CATEGORY_NOT_FOUND", "Model library category was not found."));
    }

    private ModelLibraryItemEntity requireItem(long itemId) {
        return itemRepository.findById(itemId)
                .orElseThrow(() -> new NotFoundException("MODEL_LIBRARY_ITEM_NOT_FOUND", "Model library item was not found."));
    }

    private CategoryView toCategoryView(ModelLibraryCategoryEntity category) {
        return new CategoryView(category.getId(), category.getName(), category.getStatus(), category.getSortOrder(),
                itemRepository.countByCategoryId(category.getId()), category.getCreatedAt(), category.getUpdatedAt());
    }

    private ItemView toItemView(ModelLibraryItemEntity item) {
        String categoryName = categoryRepository.findById(item.getCategoryId()).map(ModelLibraryCategoryEntity::getName).orElse(null);
        return new ItemView(item.getId(), item.getModelId(), item.getVersionNo(), item.getName(),
                item.getCategoryId(), categoryName, item.getTags(), item.getStatus(), item.getStoragePath(),
                item.getThumbnailPath(), item.getFileSize(), item.getContentHash(), item.getMetadataJson(),
                item.getRevision(), item.getCreatedAt(), item.getUpdatedAt());
    }

    private static String requireText(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        return value.trim();
    }

    private static String normalize(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static String requireStatus(String value, String fallback, Set<String> allowed, String code) {
        String status = StringUtils.hasText(value) ? value.trim().toUpperCase() : fallback;
        if (!allowed.contains(status)) {
            throw new ValidationException(code, "Unsupported status: " + status);
        }
        return status;
    }

    public record CategoryView(long id, String name, String status, int sortOrder, long itemCount,
                               Instant createdAt, Instant updatedAt) {
    }

    public record ItemView(long id, String modelId, int versionNo, String name, long categoryId,
                           String categoryName, String tags, String status, String storagePath,
                           String thumbnailPath, long fileSize, String contentHash, String metadataJson,
                           int revision, Instant createdAt, Instant updatedAt) {
    }

    public record LibraryUseView(long itemId, long workspaceId, String operationId, boolean alreadyUsed,
                                 Instant usedAt) {
    }

    public record LibraryResourceView(long itemId, String name, String storagePath, String thumbnailPath,
                                      String contentHash, long fileSize, String metadataJson) {
    }

    public record SaveCategoryCommand(String name, String status, Integer sortOrder) {
    }

    public record SaveItemCommand(String modelId, Integer versionNo, String name, Long categoryId,
                                  String tags, String status, String storagePath, String thumbnailPath,
                                  Long fileSize, String contentHash, String metadataJson, Integer revision) {
    }

    public record ItemQuery(String keyword, Long categoryId, String status, int page, int size) {
    }

    public record UseCommand(Long itemId, String contentHash, Long workspaceId, String operationId) {
    }

    public record ResourceQuery(Long workspaceId, List<Long> resourceIds) {
    }
}
