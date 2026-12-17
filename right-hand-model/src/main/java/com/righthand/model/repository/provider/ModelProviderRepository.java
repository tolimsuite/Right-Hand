package com.righthand.model.repository.provider;

import com.righthand.model.entity.provider.ModelProviderEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ModelProviderRepository extends JpaRepository<ModelProviderEntity, Long> {
    Optional<ModelProviderEntity> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, long id);

    Page<ModelProviderEntity> findAllByOrderByIdDesc(Pageable pageable);
}
