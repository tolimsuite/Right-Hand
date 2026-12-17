package com.righthand.model.repository.provider;

import com.righthand.model.entity.provider.ModelNewApiCatalogEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelNewApiCatalogRepository extends JpaRepository<ModelNewApiCatalogEntity, Long> {
    List<ModelNewApiCatalogEntity> findByProviderIdAndGroupNameOrderByExternalModelAsc(Long providerId, String groupName);
    Page<ModelNewApiCatalogEntity> findByProviderIdAndGroupNameOrderByExternalModelAsc(Long providerId, String groupName, Pageable pageable);
    Optional<ModelNewApiCatalogEntity> findByProviderIdAndGroupNameAndExternalModel(Long providerId, String groupName, String externalModel);
    List<ModelNewApiCatalogEntity> findByProviderId(Long providerId);
}
