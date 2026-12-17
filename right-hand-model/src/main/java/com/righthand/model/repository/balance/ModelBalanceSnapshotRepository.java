package com.righthand.model.repository.balance;

import com.righthand.model.entity.balance.ModelBalanceSnapshotEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelBalanceSnapshotRepository extends JpaRepository<ModelBalanceSnapshotEntity, Long> {
    Optional<ModelBalanceSnapshotEntity> findFirstByProviderIdOrderByCheckedAtDescIdDesc(Long providerId);
    Page<ModelBalanceSnapshotEntity> findByProviderIdOrderByCheckedAtDescIdDesc(Long providerId, Pageable pageable);
    List<ModelBalanceSnapshotEntity> findByProviderIdOrderByCheckedAtDescIdDesc(Long providerId);
}
