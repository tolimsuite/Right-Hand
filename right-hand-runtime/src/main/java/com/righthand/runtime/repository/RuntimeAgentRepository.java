package com.righthand.runtime.repository;

import com.righthand.runtime.entity.RuntimeAgentEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RuntimeAgentRepository
        extends JpaRepository<RuntimeAgentEntity, Long>, JpaSpecificationExecutor<RuntimeAgentEntity> {
    Optional<RuntimeAgentEntity> findByAgentCode(String agentCode);

    boolean existsByAgentCode(String agentCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select agent from RuntimeAgentEntity agent where agent.id = :id")
    Optional<RuntimeAgentEntity> findByIdForUpdate(@Param("id") long id);
}
