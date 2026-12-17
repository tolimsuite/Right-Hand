package com.righthand.runtime.repository;

import com.righthand.runtime.entity.RuntimeModuleBindingEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RuntimeModuleBindingRepository extends JpaRepository<RuntimeModuleBindingEntity, Long> {
    List<RuntimeModuleBindingEntity> findAllByOrderByModuleCodeAsc();

    List<RuntimeModuleBindingEntity> findByAgentIdOrderByModuleCodeAsc(long agentId);

    List<RuntimeModuleBindingEntity> findByAgentVersionIdOrderByModuleCodeAsc(long agentVersionId);

    Optional<RuntimeModuleBindingEntity> findByModuleCode(String moduleCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select binding from RuntimeModuleBindingEntity binding where binding.moduleCode = :moduleCode")
    Optional<RuntimeModuleBindingEntity> findByModuleCodeForUpdate(@Param("moduleCode") String moduleCode);
}
