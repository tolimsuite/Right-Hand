package com.righthand.model.repository.model;

import com.righthand.model.entity.model.ModelFuncConfigEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelFuncConfigRepository extends JpaRepository<ModelFuncConfigEntity, Long>, JpaSpecificationExecutor<ModelFuncConfigEntity> {
    Optional<ModelFuncConfigEntity> findByFuncCode(String funcCode);
    boolean existsByFuncCode(String funcCode);
    boolean existsByFuncCodeAndIdNot(String funcCode, Long id);
}
