package com.righthand.realtime.repository;

import com.righthand.realtime.service.outbox.RealtimeOutboxEntry;
import com.righthand.realtime.service.hub.RealtimeSignal;
import com.righthand.realtime.service.outbox.RealtimeSignalOutbox;
import com.righthand.realtime.service.outbox.RealtimeSignalOutboxRetention;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalLong;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Repository
public class JdbcRealtimeSignalOutbox implements RealtimeSignalOutbox, RealtimeSignalOutboxRetention {
    private static final String TABLE = "rh_realtime_signal_outbox";

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate appendTransaction;
    private final TransactionTemplate retentionTransaction;
    private final Clock clock;

    public JdbcRealtimeSignalOutbox(
            JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager, Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
        this.appendTransaction = new TransactionTemplate(transactionManager);
        this.appendTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.retentionTransaction = new TransactionTemplate(transactionManager);
        this.retentionTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public OptionalLong append(String channel, long seq) {
        if (channel == null || channel.isBlank()) {
            throw new IllegalArgumentException("channel must not be blank");
        }
        if (seq < 1) {
            throw new IllegalArgumentException("seq must be positive: " + seq);
        }
        try {
            Long id = appendTransaction.execute(status -> insert(channel, seq));
            if (id == null) {
                throw new IllegalStateException("Realtime outbox insert returned no identifier");
            }
            return OptionalLong.of(id);
        } catch (DuplicateKeyException exception) {
            return OptionalLong.empty();
        }
    }

    @Override
    public long latestId() {
        return jdbcTemplate.queryForObject("select coalesce(max(id), 0) from " + TABLE, Long.class);
    }

    @Override
    public List<RealtimeOutboxEntry> readAfter(long afterId, int limit) {
        if (afterId < 0) {
            throw new IllegalArgumentException("afterId must not be negative: " + afterId);
        }
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
        return jdbcTemplate.query(
                "select id, channel, seq from " + TABLE + " where id > ? order by id asc limit ?",
                (rs, rowNum) -> new RealtimeOutboxEntry(
                        rs.getLong("id"),
                        new RealtimeSignal(rs.getString("channel"), rs.getLong("seq"))),
                afterId,
                limit);
    }

    @Override
    public List<RealtimeSignal> readHistory(String channel, long afterSeq, int limit) {
        if (channel == null || channel.isBlank()) {
            throw new IllegalArgumentException("channel must not be blank");
        }
        if (afterSeq < 0) {
            throw new IllegalArgumentException("afterSeq must not be negative: " + afterSeq);
        }
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
        List<RealtimeSignal> descending = jdbcTemplate.query(
                "select channel, seq from " + TABLE
                        + " where channel = ? and seq > ? order by seq desc limit ?",
                (rs, rowNum) -> new RealtimeSignal(rs.getString("channel"), rs.getLong("seq")),
                channel,
                afterSeq,
                limit);
        List<RealtimeSignal> ascending = new ArrayList<>(descending);
        Collections.reverse(ascending);
        return ascending;
    }

    @Override
    public int deleteCreatedBefore(Instant cutoff, int batchSize) {
        Integer deleted = retentionTransaction.execute(status -> jdbcTemplate.update(
                "delete from " + TABLE + " where id in (select id from " + TABLE
                        + " where created_at < ? order by id limit ?)",
                OffsetDateTime.ofInstant(cutoff, ZoneOffset.UTC),
                batchSize));
        if (deleted == null) {
            throw new IllegalStateException("Realtime outbox retention delete returned no count");
        }
        return deleted;
    }

    private long insert(String channel, long seq) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "insert into " + TABLE + " (channel, seq, created_at) values (?, ?, ?)",
                    new String[] {"id"});
            statement.setString(1, channel);
            statement.setLong(2, seq);
            statement.setTimestamp(3, Timestamp.from(clock.instant()));
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Realtime outbox insert returned no identifier");
        }
        return key.longValue();
    }
}
