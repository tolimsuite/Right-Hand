package com.righthand.admin.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminPromptRepository extends JpaRepository<AdminPromptEntity, Long> {
    List<AdminPromptEntity> findAllByOrderByUpdatedAtDescIdDesc();

    List<AdminPromptEntity> findByEnabledTrueOrderByUpdatedAtDescIdDesc();
}
