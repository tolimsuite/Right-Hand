package cn.tolim.righthand.domain.identity;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class InMemoryUserRepository implements UserRepository {

    private final Map<Id, User> users = new LinkedHashMap<>();

    @Override
    public Optional<User> findByBrainIdSubject(String brainIdSubject) {
        return users.values().stream()
                .filter(user -> user.brainIdSubject().equals(brainIdSubject))
                .findFirst();
    }

    @Override
    public Optional<User> findById(Id userId) {
        return Optional.ofNullable(users.get(userId));
    }

    @Override
    public PageResponse<User> page(PageRequest page) {
        List<User> ordered = users.values().stream()
                .sorted(Comparator.comparing(User::createdAt).reversed()
                        .thenComparing(user -> user.userId().value(), Comparator.reverseOrder()))
                .toList();
        List<User> items = ordered.stream().skip(page.offset()).limit(page.size()).toList();
        return PageResponse.of(items, ordered.size(), page);
    }

    @Override
    public boolean insertIfAbsent(User user) {
        if (users.containsKey(user.userId()) || findByBrainIdSubject(user.brainIdSubject()).isPresent()) {
            return false;
        }
        users.put(user.userId(), user);
        return true;
    }

    @Override
    public boolean updateProfile(Id userId, String name, String email, Instant updatedAt) {
        User existing = users.get(userId);
        if (existing == null) {
            return false;
        }
        users.put(userId, existing.withProfile(name, email, updatedAt));
        return true;
    }

    @Override
    public boolean updateStatus(Id userId, UserStatus status, Instant updatedAt) {
        User existing = users.get(userId);
        if (existing == null) {
            return false;
        }
        users.put(userId, existing.withStatus(status, updatedAt));
        return true;
    }

    List<User> all() {
        return new ArrayList<>(users.values());
    }
}
