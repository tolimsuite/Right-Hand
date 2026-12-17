package com.righthand.model.repository.balance;

import com.righthand.model.entity.balance.ModelBalanceIncidentEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelBalanceIncidentRepository extends JpaRepository<ModelBalanceIncidentEntity, Long>, JpaSpecificationExecutor<ModelBalanceIncidentEntity> {
    List<ModelBalanceIncidentEntity> findByProviderIdAndStatusIn(Long providerId, Collection<String> statuses);
    Optional<ModelBalanceIncidentEntity> findFirstByProviderIdAndStatusInOrderByIdDesc(Long providerId, Collection<String> statuses);
    Optional<ModelBalanceIncidentEntity> findByIdAndProviderId(Long id, Long providerId);
}
