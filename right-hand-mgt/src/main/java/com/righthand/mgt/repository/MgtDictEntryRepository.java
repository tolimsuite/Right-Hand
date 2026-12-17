package com.righthand.mgt.repository;

import com.righthand.mgt.entity.MgtDictEntryEntity;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtDictEntryRepository extends JpaRepository<MgtDictEntryEntity, Long> {
    Page<MgtDictEntryEntity> findByTypeId(long typeId, Pageable pageable);

    List<MgtDictEntryEntity> findByTypeIdOrderBySortOrderAscIdAsc(long typeId);

    boolean existsByTypeIdAndEntryValue(long typeId, String entryValue);

    void deleteByTypeId(long typeId);
}
