package com.righthand.mgt.repository;

import com.righthand.mgt.entity.MgtContentReviewEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtContentReviewRepository extends JpaRepository<MgtContentReviewEntity, Long> {
    Page<MgtContentReviewEntity> findByStatusOrderBySubmittedAtAscIdAsc(String status, Pageable pageable);

    Page<MgtContentReviewEntity> findByOwnerUserIdOrderBySubmittedAtDescIdDesc(long ownerUserId, Pageable pageable);

    Page<MgtContentReviewEntity> findAllByOrderBySubmittedAtDescIdDesc(Pageable pageable);

    Optional<MgtContentReviewEntity> findFirstByTargetTypeAndTargetIdAndStatusOrderByIdDesc(
            String targetType, long targetId, String status);
}
