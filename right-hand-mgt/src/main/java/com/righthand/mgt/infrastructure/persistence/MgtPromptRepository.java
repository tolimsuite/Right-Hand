package com.righthand.mgt.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtPromptRepository extends JpaRepository<MgtPromptEntity, Long> {
    List<MgtPromptEntity> findAllByOrderByUpdatedAtDescIdDesc();

    List<MgtPromptEntity> findByEnabledTrueOrderByUpdatedAtDescIdDesc();
}
