package com.righthand.studio.repository;

import com.righthand.studio.entity.StudioEpisodeEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudioEpisodeRepository extends JpaRepository<StudioEpisodeEntity, Long> {
    Page<StudioEpisodeEntity> findByWorkIdOrderByEpisodeNoAscIdAsc(long workId, Pageable pageable);

    List<StudioEpisodeEntity> findByWorkIdOrderByEpisodeNoAscIdAsc(long workId);

    boolean existsByWorkIdAndEpisodeNo(long workId, int episodeNo);

    @Query("select coalesce(max(episode.episodeNo), 0) from StudioEpisodeEntity episode "
            + "where episode.workId = :workId")
    Long findMaxEpisodeNo(@Param("workId") long workId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select episode from StudioEpisodeEntity episode where episode.id = :episodeId")
    Optional<StudioEpisodeEntity> findByIdForUpdate(@Param("episodeId") long episodeId);
}
