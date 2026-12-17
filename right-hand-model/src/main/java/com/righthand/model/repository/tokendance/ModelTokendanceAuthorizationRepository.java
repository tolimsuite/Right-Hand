package com.righthand.model.repository.tokendance;

import com.righthand.model.entity.tokendance.ModelTokendanceAuthorizationEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelTokendanceAuthorizationRepository extends JpaRepository<ModelTokendanceAuthorizationEntity, Long> {
    Optional<ModelTokendanceAuthorizationEntity> findByAuthorizationRef(String authorizationRef);
}
