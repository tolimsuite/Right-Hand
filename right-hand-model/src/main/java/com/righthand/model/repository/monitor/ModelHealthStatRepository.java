package com.righthand.model.repository.monitor;

import com.righthand.model.entity.monitor.ModelHealthStatEntity;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelHealthStatRepository extends JpaRepository<ModelHealthStatEntity, Long>, JpaSpecificationExecutor<ModelHealthStatEntity> {
    Optional<ModelHealthStatEntity> findByBucketTimeAndModelCode(Instant bucketTime, String modelCode);
    List<ModelHealthStatEntity> findByModelCode(String modelCode);
}
