package com.righthand.assistant.repository.session;

import com.righthand.assistant.entity.session.AssistantMessageEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssistantMessageRepository extends JpaRepository<AssistantMessageEntity, Long> {
    Optional<AssistantMessageEntity> findByOwnerUserIdAndClientRequestId(long ownerUserId, String clientRequestId);

    long countBySessionId(long sessionId);

    @Query("select coalesce(max(message.seq), 0) from AssistantMessageEntity message where message.sessionId = :sessionId")
    Long findMaxSeq(@Param("sessionId") long sessionId);

    List<AssistantMessageEntity> findBySessionIdAndSeqGreaterThanOrderBySeqAsc(
            long sessionId, long seq, Pageable pageable);

    List<AssistantMessageEntity> findBySessionIdAndSeqLessThanEqualOrderBySeqDesc(
            long sessionId, long seq, Pageable pageable);
}
