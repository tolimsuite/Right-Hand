package com.righthand.notification.repository;

import com.righthand.notification.entity.NotificationCampaignRecipientEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationCampaignRecipientRepository
        extends JpaRepository<NotificationCampaignRecipientEntity, Long> {
    @Query("select recipient.userId from NotificationCampaignRecipientEntity recipient"
            + " where recipient.campaignId = :campaignId order by recipient.userId asc")
    List<Long> findUserIdsByCampaignId(@Param("campaignId") long campaignId);

    List<NotificationCampaignRecipientEntity> findByCampaignIdInOrderByCampaignIdAscUserIdAsc(
            Collection<Long> campaignIds);

    @Modifying
    @Query("delete from NotificationCampaignRecipientEntity recipient where recipient.campaignId = :campaignId")
    int deleteByCampaignId(@Param("campaignId") long campaignId);
}
