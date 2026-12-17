package com.righthand.assistant.repository.source;

import com.righthand.assistant.entity.source.AssistantSourceImportPartEntity;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssistantSourceImportPartRepository extends JpaRepository<AssistantSourceImportPartEntity, Long> {
    List<AssistantSourceImportPartEntity> findByImportIdOrderByPartIndexAsc(long importId);

    Page<AssistantSourceImportPartEntity> findByImportIdOrderByPartIndexAsc(long importId, Pageable pageable);

    List<AssistantSourceImportPartEntity> findByImportIdAndStatusOrderByPartIndexAsc(
            long importId, String status, Pageable pageable);

    long countByImportIdAndStatus(long importId, String status);
}
