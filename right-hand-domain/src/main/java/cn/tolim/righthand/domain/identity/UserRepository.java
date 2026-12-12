package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;

import java.time.Instant;
import java.util.Optional;

public interface UserRepository {

    Optional<User> findByBrainIdSubject(String brainIdSubject);

    Optional<User> findById(Id userId);

    PageResponse<User> page(PageRequest page);

    boolean insertIfAbsent(User user);

    boolean updateProfile(Id userId, String name, String email, Instant updatedAt);

    boolean updateStatus(Id userId, UserStatus status, Instant updatedAt);
}
