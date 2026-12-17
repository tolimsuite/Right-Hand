package com.righthand.model.repository.tokendance;

import com.righthand.model.entity.tokendance.ModelTokendanceCatalogEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelTokendanceCatalogRepository extends JpaRepository<ModelTokendanceCatalogEntity, Long>, JpaSpecificationExecutor<ModelTokendanceCatalogEntity> {
    Optional<ModelTokendanceCatalogEntity> findByExternalModelId(String externalModelId);
    Page<ModelTokendanceCatalogEntity> findAllByOrderByExternalModelIdAsc(Pageable pageable);
    List<ModelTokendanceCatalogEntity> findAllByOrderByExternalModelIdAsc();
}
