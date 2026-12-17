package com.righthand.identity.repository;

import com.righthand.identity.entity.IdentityUserEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdentityUserRepository extends JpaRepository<IdentityUserEntity, Long> {
    Optional<IdentityUserEntity> findByIssuerAndSubject(String issuer, String subject);

    List<IdentityUserEntity> findByIssuerAndUsernameOrderByIdAsc(String issuer, String username);
}
