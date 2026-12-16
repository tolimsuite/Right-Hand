package com.righthand.admin.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminContentReviewRepository extends JpaRepository<AdminContentReviewEntity, Long> {
    Page<AdminContentReviewEntity> findByStatusOrderBySubmittedAtAscIdAsc(String status, Pageable pageable);

    Page<AdminContentReviewEntity> findByOwnerUserIdOrderBySubmittedAtDescIdDesc(long ownerUserId, Pageable pageable);

    Page<AdminContentReviewEntity> findAllByOrderBySubmittedAtDescIdDesc(Pageable pageable);

    Optional<AdminContentReviewEntity> findFirstByTargetTypeAndTargetIdAndStatusOrderByIdDesc(
            String targetType, long targetId, String status);
}
