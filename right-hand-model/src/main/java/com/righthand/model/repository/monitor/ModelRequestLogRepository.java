package com.righthand.model.repository.monitor;

import com.righthand.model.entity.monitor.ModelRequestLogEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelRequestLogRepository extends JpaRepository<ModelRequestLogEntity, Long>, JpaSpecificationExecutor<ModelRequestLogEntity> {
    List<ModelRequestLogEntity> findByProviderCode(String providerCode);
    List<ModelRequestLogEntity> findByModelCodeOrderByStartedAtDesc(String modelCode);
}
