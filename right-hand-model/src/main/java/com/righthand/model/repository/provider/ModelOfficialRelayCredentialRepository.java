package com.righthand.model.repository.provider;

import com.righthand.model.entity.provider.ModelOfficialRelayCredentialEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelOfficialRelayCredentialRepository extends JpaRepository<ModelOfficialRelayCredentialEntity, Long> {
    Optional<ModelOfficialRelayCredentialEntity> findByProviderId(Long providerId);
}
