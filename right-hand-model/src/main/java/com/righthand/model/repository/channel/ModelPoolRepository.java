package com.righthand.model.repository.channel;

import com.righthand.model.entity.channel.ModelPoolEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelPoolRepository extends JpaRepository<ModelPoolEntity, Long>, JpaSpecificationExecutor<ModelPoolEntity> {
    Optional<ModelPoolEntity> findByCode(String code);
    boolean existsByCode(String code);
    boolean existsByCodeAndIdNot(String code, Long id);
    Page<ModelPoolEntity> findAllByOrderByIdDesc(Pageable pageable);
    Page<ModelPoolEntity> findByEnabledOrderByIdDesc(boolean enabled, Pageable pageable);
    List<ModelPoolEntity> findAllByOrderBySortOrderAscIdAsc();
}
