package com.righthand.model.repository.balance;

import com.righthand.model.entity.balance.ModelBalanceRecipientEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelBalanceRecipientRepository extends JpaRepository<ModelBalanceRecipientEntity, Long> {
    Optional<ModelBalanceRecipientEntity> findByChannelAndTargetHash(String channel, String targetHash);
    List<ModelBalanceRecipientEntity> findAllByOrderByIdAsc();
    Page<ModelBalanceRecipientEntity> findAllByOrderByIdAsc(Pageable pageable);
    List<ModelBalanceRecipientEntity> findAllByEnabledTrueOrderByIdAsc();
}
