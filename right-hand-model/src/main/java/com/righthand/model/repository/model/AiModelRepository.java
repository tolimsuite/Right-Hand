package com.righthand.model.repository.model;

import com.righthand.model.entity.model.AiModelEntity;
import com.righthand.model.entity.provider.ModelProviderEntity;
import com.righthand.model.service.model.AvailableModelView;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiModelRepository extends JpaRepository<AiModelEntity, Long> {
    Optional<AiModelEntity> findByModelCode(String modelCode);

    List<AiModelEntity> findByModelCodeIn(Collection<String> modelCodes);

    boolean existsByModelCode(String modelCode);

    boolean existsByModelCodeAndIdNot(String modelCode, long id);

    Page<AiModelEntity> findAllByOrderByIdDesc(Pageable pageable);

    Page<AiModelEntity> findByCapabilityOrderByIdDesc(String capability, Pageable pageable);

    List<AiModelEntity> findByProviderIdOrderByIdAsc(long providerId);

    List<AiModelEntity> findAllByOrderByIdAsc();

    Optional<AiModelEntity> findByModelCodeAndProviderId(String modelCode, long providerId);

    long countByProviderId(long providerId);

    long countByEnabledTrue();

    List<AiModelEntity> findByCapabilityAndEnabledTrueOrderByIdAsc(String capability);

    @Query(
            value = "select new com.righthand.model.service.model.AvailableModelView("
                    + "model.modelCode, model.displayName, model.capability, model.unitCost, "
                    + "provider.code, provider.displayName, provider.protocol) "
                    + "from AiModelEntity model, ModelProviderEntity provider "
                    + "where model.providerId = provider.id and model.enabled = true "
                    + "and model.lifecycleStatus = 'ACTIVE' "
                    + "and provider.enabled = true order by model.id asc",
            countQuery = "select count(model) from AiModelEntity model, ModelProviderEntity provider "
                    + "where model.providerId = provider.id and model.enabled = true "
                    + "and model.lifecycleStatus = 'ACTIVE' and provider.enabled = true")
    Page<AvailableModelView> findAvailableModels(Pageable pageable);

    @Query(
            value = "select new com.righthand.model.service.model.AvailableModelView("
                    + "model.modelCode, model.displayName, model.capability, model.unitCost, "
                    + "provider.code, provider.displayName, provider.protocol) "
                    + "from AiModelEntity model, ModelProviderEntity provider "
                    + "where model.providerId = provider.id and model.enabled = true "
                    + "and model.lifecycleStatus = 'ACTIVE' "
                    + "and provider.enabled = true and model.capability = :capability "
                    + "order by model.id asc",
            countQuery = "select count(model) from AiModelEntity model, ModelProviderEntity provider "
                    + "where model.providerId = provider.id and model.enabled = true "
                    + "and model.lifecycleStatus = 'ACTIVE' and provider.enabled = true and model.capability = :capability")
    Page<AvailableModelView> findAvailableModelsByCapability(
            @Param("capability") String capability, Pageable pageable);

    @Query(
            "select new com.righthand.model.service.model.AvailableModelView("
                    + "model.modelCode, model.displayName, model.capability, model.unitCost, "
                    + "provider.code, provider.displayName, provider.protocol) "
                    + "from AiModelEntity model, ModelProviderEntity provider "
                    + "where model.providerId = provider.id and model.enabled = true "
                    + "and model.lifecycleStatus = 'ACTIVE' "
                    + "and provider.enabled = true and model.capability = :capability "
                    + "order by model.id asc")
    List<AvailableModelView> findAllAvailableModelsByCapability(@Param("capability") String capability);
}
