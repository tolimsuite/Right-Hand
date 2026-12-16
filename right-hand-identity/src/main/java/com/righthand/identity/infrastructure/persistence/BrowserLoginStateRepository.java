package com.righthand.identity.infrastructure.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BrowserLoginStateRepository {
    private static final String TABLE = "rh_browser_login_state";
    private final JdbcTemplate jdbcTemplate;

    public BrowserLoginStateRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void create(
            String state, String codeVerifier, String redirectUri, Instant expiresAt, Instant createdAt) {
        jdbcTemplate.update(
                "insert into " + TABLE
                        + " (state, code_verifier, redirect_uri, expires_at, consumed_at, created_at)"
                        + " values (?, ?, ?, ?, null, ?)",
                state,
                codeVerifier,
                redirectUri,
                Timestamp.from(expiresAt),
                Timestamp.from(createdAt));
    }

    public Optional<ConsumedBrowserLoginState> consume(String state, Instant now) {
        List<ConsumedBrowserLoginState> rows = jdbcTemplate.query(
                "select code_verifier, redirect_uri from " + TABLE
                        + " where state = ? and consumed_at is null and expires_at > ? for update",
                (rs, rowNum) -> new ConsumedBrowserLoginState(
                        rs.getString("code_verifier"), rs.getString("redirect_uri")),
                state,
                Timestamp.from(now));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        int updated = jdbcTemplate.update(
                "update " + TABLE + " set consumed_at = ? where state = ? and consumed_at is null",
                Timestamp.from(now),
                state);
        if (updated != 1) {
            throw new IllegalStateException(
                    "Browser login state consumption updated " + updated + " rows for a locked state");
        }
        return Optional.of(rows.get(0));
    }

    public int deleteExpired(Instant now) {
        return jdbcTemplate.update("delete from " + TABLE + " where expires_at <= ?", Timestamp.from(now));
    }
}
