package com.righthand.runtime.repository;

import com.righthand.runtime.entity.RuntimeTestGrantEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RuntimeTestGrantRepository extends JpaRepository<RuntimeTestGrantEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select grant from RuntimeTestGrantEntity grant where grant.id = :id")
    Optional<RuntimeTestGrantEntity> findByIdForUpdate(@Param("id") long id);
}
