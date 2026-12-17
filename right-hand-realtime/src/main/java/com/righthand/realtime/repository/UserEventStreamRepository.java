package com.righthand.realtime.repository;

import com.righthand.realtime.entity.UserEventStreamEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserEventStreamRepository extends JpaRepository<UserEventStreamEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select eventStream from UserEventStreamEntity eventStream where eventStream.userId = :userId")
    Optional<UserEventStreamEntity> findByUserIdForUpdate(@Param("userId") long userId);
}
