package com.righthand.model.repository.provider;

import com.righthand.model.entity.provider.ModelOfficialRelaySelectionEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelOfficialRelaySelectionRepository extends JpaRepository<ModelOfficialRelaySelectionEntity, Long> {
    List<ModelOfficialRelaySelectionEntity> findByProviderIdOrderByModelIdAsc(Long providerId);
    Optional<ModelOfficialRelaySelectionEntity> findByProviderIdAndModelId(Long providerId, Long modelId);
    long countByModelId(Long modelId);
    List<ModelOfficialRelaySelectionEntity> findByModelId(Long modelId);
}
