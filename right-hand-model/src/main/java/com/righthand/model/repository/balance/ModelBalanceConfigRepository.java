package com.righthand.model.repository.balance;

import com.righthand.model.entity.balance.ModelBalanceConfigEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelBalanceConfigRepository extends JpaRepository<ModelBalanceConfigEntity, Long> {
    Optional<ModelBalanceConfigEntity> findByProviderId(Long providerId);
    List<ModelBalanceConfigEntity> findAllByOrderByProviderIdAsc();
}
