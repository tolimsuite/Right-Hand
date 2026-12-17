package com.righthand.model.repository.provider;

import com.righthand.model.entity.provider.ModelNewApiTokenEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelNewApiTokenRepository extends JpaRepository<ModelNewApiTokenEntity, Long> {
    List<ModelNewApiTokenEntity> findByProviderIdOrderByUpstreamTokenIdAsc(Long providerId);
    Page<ModelNewApiTokenEntity> findByProviderIdOrderByUpstreamTokenIdAsc(Long providerId, Pageable pageable);
    Optional<ModelNewApiTokenEntity> findByProviderIdAndUpstreamTokenId(Long providerId, Long upstreamTokenId);
    Optional<ModelNewApiTokenEntity> findTopByProviderIdOrderByUpstreamTokenIdDesc(Long providerId);
}
