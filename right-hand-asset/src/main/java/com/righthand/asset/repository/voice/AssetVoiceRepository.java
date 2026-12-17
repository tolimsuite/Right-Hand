package com.righthand.asset.repository.voice;

import com.righthand.asset.entity.voice.AssetVoiceEntity;
import com.righthand.asset.entity.voice.AssetVoiceTagEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetVoiceRepository extends JpaRepository<AssetVoiceEntity, Long> {
    @Query("select v from AssetVoiceEntity v where v.deletedAt is null and v.status = 'ENABLED'"
            + " and (v.ownerUserId = 0 or v.ownerUserId = :ownerUserId)"
            + " and (:keyword is null or lower(v.voiceName) like lower(concat('%', :keyword, '%'))"
            + " or lower(v.voiceCode) like lower(concat('%', :keyword, '%')))"
            + " and (:language is null or v.language = :language)"
            + " and (:gender is null or v.gender = :gender)"
            + " and (:tagType is null or exists (select t.id from AssetVoiceTagEntity t"
            + " where t.voiceId = v.id and t.tagType = :tagType"
            + " and (:tagCode is null or t.tagCode = :tagCode)))"
            + " order by v.sortOrder desc, v.id asc")
    Page<AssetVoiceEntity> search(
            @Param("ownerUserId") long ownerUserId,
            @Param("keyword") String keyword,
            @Param("language") String language,
            @Param("gender") String gender,
            @Param("tagType") String tagType,
            @Param("tagCode") String tagCode,
            Pageable pageable);
}
