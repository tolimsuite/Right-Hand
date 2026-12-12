package cn.tolim.righthand.infra.identity;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.domain.identity.UserStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class JdbcUserRepository implements UserRepository {

    private static final String COLUMNS = "user_id, brainid_sub, name, email, status, created_at, updated_at";

    private final JdbcClient jdbc;

    public JdbcUserRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public Optional<User> findByBrainIdSubject(String brainIdSubject) {
        Validate.notBlank(brainIdSubject, "brainIdSubject");
        return jdbc.sql("select " + COLUMNS + " from users where brainid_sub = :brainIdSubject")
                .param("brainIdSubject", brainIdSubject)
                .query(JdbcUserRepository::mapUser)
                .optional();
    }

    @Override
    public Optional<User> findById(Id userId) {
        Validate.notNull(userId, "userId");
        return jdbc.sql("select " + COLUMNS + " from users where user_id = :userId")
                .param("userId", UUID.fromString(userId.value()))
                .query(JdbcUserRepository::mapUser)
                .optional();
    }

    @Override
    public PageResponse<User> page(PageRequest page) {
        Validate.notNull(page, "page");
        List<User> items = jdbc.sql("select " + COLUMNS + " from users"
                        + " order by created_at desc, user_id desc limit :limit offset :offset")
                .param("limit", page.size())
                .param("offset", page.offset())
                .query(JdbcUserRepository::mapUser)
                .list();
        Long total = jdbc.sql("select count(*) from users").query(Long.class).single();
        return PageResponse.of(items, total, page);
    }

    @Override
    public boolean insertIfAbsent(User user) {
        Validate.notNull(user, "user");
        return jdbc.sql("""
                        insert into users (user_id, brainid_sub, name, email, status, created_at, updated_at)
                        values (:userId, :brainIdSubject, :name, :email, :status, :createdAt, :updatedAt)
                        on conflict (brainid_sub) do nothing
                        """)
                .param("userId", UUID.fromString(user.userId().value()))
                .param("brainIdSubject", user.brainIdSubject())
                .param("name", user.name())
                .param("email", user.email())
                .param("status", user.status().name())
                .param("createdAt", user.createdAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", user.updatedAt().atOffset(ZoneOffset.UTC))
                .update() > 0;
    }

    @Override
    public boolean updateProfile(Id userId, String name, String email, Instant updatedAt) {
        Validate.notNull(userId, "userId");
        Validate.notBlank(name, "name");
        Validate.notNull(updatedAt, "updatedAt");
        return jdbc.sql("update users set name = :name, email = :email, updated_at = :updatedAt"
                        + " where user_id = :userId")
                .param("userId", UUID.fromString(userId.value()))
                .param("name", name)
                .param("email", email)
                .param("updatedAt", updatedAt.atOffset(ZoneOffset.UTC))
                .update() > 0;
    }

    @Override
    public boolean updateStatus(Id userId, UserStatus status, Instant updatedAt) {
        Validate.notNull(userId, "userId");
        Validate.notNull(status, "status");
        Validate.notNull(updatedAt, "updatedAt");
        return jdbc.sql("update users set status = :status, updated_at = :updatedAt where user_id = :userId")
                .param("userId", UUID.fromString(userId.value()))
                .param("status", status.name())
                .param("updatedAt", updatedAt.atOffset(ZoneOffset.UTC))
                .update() > 0;
    }

    private static User mapUser(ResultSet resultSet, int rowNumber) throws SQLException {
        return new User(
                Id.of(resultSet.getString("user_id")),
                resultSet.getString("brainid_sub"),
                resultSet.getString("name"),
                resultSet.getString("email"),
                UserStatus.valueOf(resultSet.getString("status")),
                instantOf(resultSet, "created_at"),
                instantOf(resultSet, "updated_at"));
    }

    private static Instant instantOf(ResultSet resultSet, String column) throws SQLException {
        return resultSet.getObject(column, OffsetDateTime.class).toInstant();
    }
}
