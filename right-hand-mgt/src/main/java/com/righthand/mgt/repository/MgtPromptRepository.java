package com.righthand.mgt.repository;

import com.righthand.mgt.entity.MgtPromptEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtPromptRepository extends JpaRepository<MgtPromptEntity, Long> {
    List<MgtPromptEntity> findAllByOrderByUpdatedAtDescIdDesc();

    List<MgtPromptEntity> findByEnabledTrueOrderByUpdatedAtDescIdDesc();
}
