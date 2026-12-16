package com.righthand.model.service;

import com.righthand.communal.page.PageResult;
import com.righthand.model.infrastructure.persistence.AiModelEntity;
import com.righthand.model.infrastructure.persistence.AiModelRepository;
import com.righthand.model.infrastructure.persistence.ModelBusinessBindingRepository;
import com.righthand.model.infrastructure.persistence.ModelChannelRepository;
import com.righthand.model.infrastructure.persistence.ModelFuncConfigEntity;
import com.righthand.model.infrastructure.persistence.ModelFuncConfigRepository;
import com.righthand.model.infrastructure.persistence.ModelPoolBindingEntity;
import com.righthand.model.infrastructure.persistence.ModelPoolBindingRepository;
import com.righthand.model.infrastructure.persistence.ModelPoolEntity;
import com.righthand.model.infrastructure.persistence.ModelPoolRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ModelPoolService {
    private final ModelPoolRepository poolRepository;
    private final ModelPoolBindingRepository bindingRepository;
    private final AiModelRepository modelRepository;
    private final ModelBusinessBindingRepository businessBindingRepository;
    private final ModelChannelRepository channelRepository;
    private final ModelFuncConfigRepository funcConfigRepository;
    private final Clock clock;

    public ModelPoolService(
            ModelPoolRepository poolRepository,
            ModelPoolBindingRepository bindingRepository,
            AiModelRepository modelRepository,
            ModelBusinessBindingRepository businessBindingRepository,
            ModelChannelRepository channelRepository,
            ModelFuncConfigRepository funcConfigRepository,
            Clock clock) {
        this.poolRepository = poolRepository;
        this.bindingRepository = bindingRepository;
        this.modelRepository = modelRepository;
        this.businessBindingRepository = businessBindingRepository;
        this.channelRepository = channelRepository;
        this.funcConfigRepository = funcConfigRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<ModelPoolView> listPools(Boolean enabled, Long modelId, int page, int size) {
        ModelPaging.of(page, size);
        List<ModelPoolEntity> pools = new ArrayList<>(poolRepository.findAllByOrderBySortOrderAscIdAsc());
        if (enabled != null) {
            pools.removeIf(pool -> pool.isEnabled() != enabled);
        }
        if (modelId != null) {
            Set<Long> boundPoolIds = new LinkedHashSet<>();
            bindingRepository.findByModelId(modelId).forEach(binding -> boundPoolIds.add(binding.getPoolId()));
            pools.removeIf(pool -> !boundPoolIds.contains(pool.getId()));
        }
        int from = Math.min(page * size, pools.size());
        int to = Math.min(from + size, pools.size());
        return new PageResult<>(pools.subList(from, to).stream().map(this::toPoolView).toList(), page, size, pools.size());
    }

    @Transactional(readOnly = true)
    public ModelPoolView getPool(long poolId) {
        return toPoolView(requirePool(poolId));
    }

    @Transactional
    public ModelPoolView createPool(SavePoolCommand command) {
        String code = requireText(command.code(), "INVALID_POOL_CODE", "code is required.");
        if (poolRepository.existsByCode(code)) {
            throw new ConflictException("MODEL_POOL_CODE_CONFLICT", "A model pool with this code already exists.");
        }
        Instant now = clock.instant();
        ModelPoolEntity pool = new ModelPoolEntity();
        pool.setCode(code);
        pool.setName(requireText(command.name(), "INVALID_POOL_NAME", "name is required."));
        pool.setDescription(normalize(command.description()));
        pool.setEnabled(command.enabled() == null || command.enabled());
        pool.setSortOrder(command.sortOrder() == null ? 0 : command.sortOrder());
        pool.setCreatedAt(now);
        pool.setUpdatedAt(now);
        return toPoolView(poolRepository.save(pool));
    }

    @Transactional
    public ModelPoolView updatePool(long poolId, SavePoolCommand command) {
        ModelPoolEntity pool = requirePool(poolId);
        String code = requireText(command.code(), "INVALID_POOL_CODE", "code is required.");
        if (poolRepository.existsByCodeAndIdNot(code, poolId)) {
            throw new ConflictException("MODEL_POOL_CODE_CONFLICT", "A model pool with this code already exists.");
        }
        pool.setCode(code);
        pool.setName(requireText(command.name(), "INVALID_POOL_NAME", "name is required."));
        pool.setDescription(normalize(command.description()));
        pool.setEnabled(command.enabled() == null || command.enabled());
        pool.setSortOrder(command.sortOrder() == null ? 0 : command.sortOrder());
        pool.setUpdatedAt(clock.instant());
        return toPoolView(poolRepository.save(pool));
    }

    @Transactional
    public ModelPoolView changePoolStatus(long poolId, boolean enabled) {
        ModelPoolEntity pool = requirePool(poolId);
        if (enabled && bindingRepository.countByPoolId(poolId) == 0) {
            throw new ConflictException("MODEL_POOL_EMPTY", "An enabled model pool must contain at least one model.");
        }
        pool.setEnabled(enabled);
        pool.setUpdatedAt(clock.instant());
        return toPoolView(poolRepository.save(pool));
    }

    @Transactional
    public void deletePool(long poolId) {
        ModelPoolEntity pool = requirePool(poolId);
        for (ModelPoolBindingEntity binding : bindingRepository.findByPoolIdOrderBySortOrderAscIdAsc(poolId)) {
            bindingRepository.delete(binding);
        }
        poolRepository.delete(pool);
    }

    @Transactional(readOnly = true)
    public PoolBindingSnapshotView queryBindings(PoolBindingQueryCommand command) {
        List<ModelPoolEntity> pools = poolRepository.findAllByOrderBySortOrderAscIdAsc();
        List<AiModelEntity> models = command.modelIds() == null || command.modelIds().isEmpty()
                ? modelRepository.findAllByOrderByIdAsc()
                : modelRepository.findAllById(command.modelIds()).stream().sorted((a, b) -> Long.compare(a.getId(), b.getId())).toList();
        Map<Long, List<Long>> poolModelIds = new LinkedHashMap<>();
        for (ModelPoolBindingEntity binding : bindingRepository.findAll()) {
            poolModelIds.computeIfAbsent(binding.getPoolId(), key -> new ArrayList<>()).add(binding.getModelId());
        }
        Map<Long, List<Long>> modelPoolIds = new LinkedHashMap<>();
        for (ModelPoolBindingEntity binding : bindingRepository.findAll()) {
            modelPoolIds.computeIfAbsent(binding.getModelId(), key -> new ArrayList<>()).add(binding.getPoolId());
        }
        List<PoolBindingPoolView> poolViews = pools.stream()
                .map(pool -> new PoolBindingPoolView(pool.getId(), pool.getCode(), pool.getName(), pool.isEnabled(),
                        List.copyOf(poolModelIds.getOrDefault(pool.getId(), List.of())),
                        poolModelIds.getOrDefault(pool.getId(), List.of()).size()))
                .toList();
        List<PoolBindingModelView> modelViews = models.stream()
                .map(model -> new PoolBindingModelView(model.getId(), model.getModelCode(), model.getDisplayName(),
                        model.getCapability(), model.isEnabled(),
                        List.copyOf(modelPoolIds.getOrDefault(model.getId(), List.of()))))
                .toList();
        return new PoolBindingSnapshotView(poolViews, modelViews);
    }

    @Transactional
    public PoolBindingChangeView bind(BindingChangeCommand command) {
        validateBindingCommand(command);
        List<Long> modelIds = distinct(command.modelIds());
        List<Long> poolIds = distinct(command.poolIds());
        validateReferences(modelIds, poolIds);
        int changed = 0;
        int unchanged = 0;
        for (Long poolId : poolIds) {
            ModelPoolEntity pool = requirePool(poolId);
            int nextSort = bindingRepository.findByPoolIdOrderBySortOrderAscIdAsc(poolId).size();
            for (Long modelId : modelIds) {
                if (bindingRepository.existsByPoolIdAndModelId(poolId, modelId)) {
                    unchanged++;
                    continue;
                }
                Instant now = clock.instant();
                ModelPoolBindingEntity binding = new ModelPoolBindingEntity();
                binding.setPoolId(poolId);
                binding.setModelId(modelId);
                binding.setSortOrder(nextSort++);
                binding.setCreatedAt(now);
                binding.setUpdatedAt(now);
                bindingRepository.save(binding);
                changed++;
            }
            pool.setUpdatedAt(clock.instant());
            poolRepository.save(pool);
        }
        return new PoolBindingChangeView(modelIds.size(), poolIds.size(), changed, unchanged);
    }

    @Transactional
    public PoolBindingChangeView unbind(BindingChangeCommand command) {
        validateBindingCommand(command);
        List<Long> modelIds = distinct(command.modelIds());
        List<Long> poolIds = distinct(command.poolIds());
        validateReferences(modelIds, poolIds);
        List<ModelPoolBindingEntity> toDelete = new ArrayList<>();
        for (Long poolId : poolIds) {
            for (Long modelId : modelIds) {
                bindingRepository.findByPoolIdAndModelId(poolId, modelId).ifPresent(toDelete::add);
            }
        }
        for (Long poolId : poolIds) {
            ModelPoolEntity pool = requirePool(poolId);
            long remaining = bindingRepository.countByPoolId(poolId)
                    - toDelete.stream().filter(binding -> binding.getPoolId().equals(poolId)).count();
            if (pool.isEnabled() && remaining == 0) {
                throw new ConflictException("MODEL_POOL_CANNOT_BE_EMPTY",
                        "An enabled model pool cannot become empty.");
            }
        }
        int changed = 0;
        int unchanged = modelIds.size() * poolIds.size() - toDelete.size();
        for (ModelPoolBindingEntity binding : toDelete) {
            bindingRepository.delete(binding);
            changed++;
        }
        return new PoolBindingChangeView(modelIds.size(), poolIds.size(), changed, unchanged);
    }

    @Transactional(readOnly = true)
    public PoolRemovalPreviewView removalPreview(BindingChangeCommand command) {
        if (command == null || command.modelIds() == null || command.modelIds().isEmpty()) {
            throw new ValidationException("INVALID_BINDING_REQUEST", "modelIds must not be empty.");
        }
        List<Long> modelIds = distinct(command.modelIds());
        List<Long> poolIds = command.poolIds() == null || command.poolIds().isEmpty()
                ? bindingRepository.findByModelIdIn(modelIds).stream().map(ModelPoolBindingEntity::getPoolId).distinct().toList()
                : distinct(command.poolIds());
        List<PoolRemovalItemView> items = new ArrayList<>();
        for (Long modelId : modelIds) {
            long businessBindings = businessBindingRepository.countByModelId(modelId);
            long channels = channelRepository.countByModelIdAndEnabledTrue(modelId);
            long functionConfigs = 0;
            for (ModelFuncConfigEntity config : funcConfigRepository.findAll()) {
                if (config.getModelIdsJson() != null && config.getModelIdsJson().matches(".*\\b" + modelId + "\\b.*")) {
                    functionConfigs++;
                }
            }
            for (Long poolId : poolIds) {
                List<Long> remaining = bindingRepository.findByPoolIdOrderBySortOrderAscIdAsc(poolId).stream()
                        .map(ModelPoolBindingEntity::getModelId)
                        .filter(candidate -> !candidate.equals(modelId))
                        .toList();
                items.add(new PoolRemovalItemView(modelId, poolId, businessBindings, channels, functionConfigs, remaining));
            }
        }
        return new PoolRemovalPreviewView(items);
    }

    private void validateBindingCommand(BindingChangeCommand command) {
        if (command == null || command.modelIds() == null || command.modelIds().isEmpty()
                || command.poolIds() == null || command.poolIds().isEmpty()) {
            throw new ValidationException("INVALID_BINDING_REQUEST", "modelIds and poolIds must not be empty.");
        }
    }

    private void validateReferences(List<Long> modelIds, List<Long> poolIds) {
        Set<Long> existingModels = new LinkedHashSet<>();
        modelRepository.findAllById(modelIds).forEach(model -> existingModels.add(model.getId()));
        for (Long modelId : modelIds) {
            if (!existingModels.contains(modelId)) {
                throw new NotFoundException("MODEL_NOT_FOUND", "Model was not found: " + modelId);
            }
        }
        for (Long poolId : poolIds) {
            requirePool(poolId);
        }
    }

    private static List<Long> distinct(List<Long> values) {
        return new ArrayList<>(new LinkedHashSet<>(values));
    }

    private ModelPoolEntity requirePool(long poolId) {
        return poolRepository.findById(poolId)
                .orElseThrow(() -> new NotFoundException("MODEL_POOL_NOT_FOUND", "Model pool was not found."));
    }

    private ModelPoolView toPoolView(ModelPoolEntity pool) {
        List<Long> modelIds = bindingRepository.findByPoolIdOrderBySortOrderAscIdAsc(pool.getId()).stream()
                .map(ModelPoolBindingEntity::getModelId).toList();
        return new ModelPoolView(pool.getId(), pool.getCode(), pool.getName(), pool.getDescription(),
                pool.isEnabled(), pool.getSortOrder(), modelIds.size(), modelIds,
                pool.getCreatedAt(), pool.getUpdatedAt());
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

    public record ModelPoolView(long id, String code, String name, String description, boolean enabled,
                                int sortOrder, int modelCount, List<Long> modelIds,
                                Instant createdAt, Instant updatedAt) {
    }

    public record PoolBindingPoolView(long poolId, String code, String name, boolean enabled,
                                      List<Long> modelIds, int modelCount) {
    }

    public record PoolBindingModelView(long modelId, String modelCode, String displayName,
                                       String capability, boolean enabled, List<Long> poolIds) {
    }

    public record PoolBindingSnapshotView(List<PoolBindingPoolView> pools, List<PoolBindingModelView> models) {
    }

    public record PoolBindingChangeView(int requestedModelCount, int requestedPoolCount,
                                        int changedRelationCount, int unchangedRelationCount) {
    }

    public record PoolRemovalItemView(long modelId, long poolId, long businessBindingCount,
                                      long channelCount, long functionConfigCount, List<Long> remainingModelIds) {
    }

    public record PoolRemovalPreviewView(List<PoolRemovalItemView> items) {
    }

    public record SavePoolCommand(String code, String name, String description, Boolean enabled, Integer sortOrder) {
    }

    public record PoolBindingQueryCommand(List<Long> modelIds) {
    }

    public record BindingChangeCommand(List<Long> modelIds, List<Long> poolIds) {
    }
}
