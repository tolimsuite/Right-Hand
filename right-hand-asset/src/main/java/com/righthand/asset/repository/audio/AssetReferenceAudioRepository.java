package com.righthand.asset.repository.audio;

import com.righthand.asset.entity.audio.AssetReferenceAudioEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetReferenceAudioRepository extends JpaRepository<AssetReferenceAudioEntity, Long> {
    Optional<AssetReferenceAudioEntity> findByIdAndDeletedAtIsNull(long id);

    @Query("select a from AssetReferenceAudioEntity a where a.ownerUserId = :ownerUserId and a.deletedAt is null"
            + " and (:projectId is null or a.projectId = :projectId)"
            + " and (:episodeId is null or a.episodeId = :episodeId)"
            + " and (:keyword is null or lower(a.audioName) like lower(concat('%', :keyword, '%')))"
            + " order by a.createdAt desc, a.id desc")
    Page<AssetReferenceAudioEntity> search(
            @Param("ownerUserId") long ownerUserId,
            @Param("projectId") Long projectId,
            @Param("episodeId") Long episodeId,
            @Param("keyword") String keyword,
            Pageable pageable);
}
