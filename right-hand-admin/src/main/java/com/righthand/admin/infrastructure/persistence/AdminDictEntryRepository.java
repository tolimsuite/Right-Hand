package com.righthand.admin.infrastructure.persistence;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminDictEntryRepository extends JpaRepository<AdminDictEntryEntity, Long> {
    Page<AdminDictEntryEntity> findByTypeId(long typeId, Pageable pageable);

    List<AdminDictEntryEntity> findByTypeIdOrderBySortOrderAscIdAsc(long typeId);

    boolean existsByTypeIdAndEntryValue(long typeId, String entryValue);

    void deleteByTypeId(long typeId);
}
