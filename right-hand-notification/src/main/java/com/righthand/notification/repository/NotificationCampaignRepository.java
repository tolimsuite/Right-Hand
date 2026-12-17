package com.righthand.notification.repository;

import com.righthand.notification.entity.NotificationCampaignEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationCampaignRepository extends JpaRepository<NotificationCampaignEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select campaign from NotificationCampaignEntity campaign where campaign.id = :id")
    Optional<NotificationCampaignEntity> findByIdForUpdate(@Param("id") long id);

    @Query("select campaign.id from NotificationCampaignEntity campaign"
            + " where campaign.status = :status and campaign.scheduledAt <= :now"
            + " order by campaign.scheduledAt asc, campaign.id asc")
    List<Long> findDueIds(
            @Param("status") String status, @Param("now") Instant now, Pageable pageable);
}
