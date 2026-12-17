package com.righthand.model.repository.model;

import com.righthand.model.entity.model.ModelParameterTemplateEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelParameterTemplateRepository extends JpaRepository<ModelParameterTemplateEntity, Long> {
    Optional<ModelParameterTemplateEntity> findByTemplateCode(String templateCode);
    boolean existsByTemplateCodeAndIdNot(String templateCode, Long id);
    Page<ModelParameterTemplateEntity> findAllByOrderByIdDesc(Pageable pageable);
}
