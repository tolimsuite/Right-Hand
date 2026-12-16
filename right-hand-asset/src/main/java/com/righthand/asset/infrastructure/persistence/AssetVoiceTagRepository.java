package com.righthand.asset.infrastructure.persistence;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AssetVoiceTagRepository extends JpaRepository<AssetVoiceTagEntity, Long> {
    List<AssetVoiceTagEntity> findByVoiceIdInOrderByTagTypeAscTagNameAsc(Collection<Long> voiceIds);

    @Query("select distinct t.tagType, t.tagCode, t.tagName from AssetVoiceTagEntity t"
            + " order by t.tagType asc, t.tagName asc")
    List<Object[]> findDistinctTags();
}
