package com.righthand.asset.repository.audio;

import com.righthand.asset.entity.audio.AssetAudioEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetAudioRepository extends JpaRepository<AssetAudioEntity, Long> {
    Optional<AssetAudioEntity> findByIdAndDeletedAtIsNull(long id);

    @Query("select a from AssetAudioEntity a where a.ownerUserId = :ownerUserId and a.deletedAt is null"
            + " and (:projectId is null or a.projectId = :projectId)"
            + " and (:episodeId is null or a.episodeId = :episodeId)"
            + " and (:keyword is null or lower(a.title) like lower(concat('%', :keyword, '%'))"
            + " or lower(coalesce(a.voiceName, '')) like lower(concat('%', :keyword, '%')))"
            + " and (:voiceName is null or lower(coalesce(a.voiceName, '')) = lower(:voiceName))"
            + " and (:emotion is null or a.emotion = :emotion)"
            + " order by a.createdAt desc, a.id desc")
    Page<AssetAudioEntity> search(
            @Param("ownerUserId") long ownerUserId,
            @Param("projectId") Long projectId,
            @Param("episodeId") Long episodeId,
            @Param("keyword") String keyword,
            @Param("voiceName") String voiceName,
            @Param("emotion") String emotion,
            Pageable pageable);
}
