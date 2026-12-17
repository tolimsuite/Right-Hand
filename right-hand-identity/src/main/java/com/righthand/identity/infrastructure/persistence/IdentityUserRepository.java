package com.righthand.identity.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdentityUserRepository extends JpaRepository<IdentityUserEntity, Long> {
    Optional<IdentityUserEntity> findByIssuerAndSubject(String issuer, String subject);

    List<IdentityUserEntity> findByIssuerAndUsernameOrderByIdAsc(String issuer, String username);
}
