package cn.tolim.righthand.infra.usage;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.usage.DailyTaskCount;
import cn.tolim.righthand.domain.usage.UsageQuery;
import cn.tolim.righthand.domain.usage.UsageSummary;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

public final class JdbcUsageQuery implements UsageQuery {

    private final JdbcClient jdbc;

    public JdbcUsageQuery(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public UsageSummary summary(Id walletId, Instant fromInclusive, Instant toExclusive) {
        TaskTotals tasks = taskTotals(fromInclusive, toExclusive);
        LedgerTotals credits = ledgerTotals(walletId, fromInclusive, toExclusive);
        return new UsageSummary(tasks.tasks(), tasks.succeeded(), tasks.failed(), tasks.cancelled(),
                tasks.retrying(), tasks.mediaTasks(), credits.reservedMinor(), credits.settledMinor(),
                credits.releasedMinor());
    }

    @Override
    public List<DailyTaskCount> dailyTaskCounts(Instant fromInclusive, Instant toExclusive) {
        return jdbc.sql("""
                        select (created_at at time zone 'UTC')::date as bucket_date,
                               count(*) as tasks,
                               count(*) filter (where status = 'SUCCEEDED') as succeeded,
                               count(*) filter (where status = 'FAILED') as failed,
                               count(*) filter (where status = 'CANCELLED') as cancelled,
                               count(*) filter (where status = 'RETRYING') as retrying,
                               count(*) filter (where lower(btrim(options ->> 'kind')) = 'media') as media_tasks
                        from tasks
                        where created_at >= :from and created_at < :to
                        group by bucket_date
                        order by bucket_date
                        """)
                .param("from", bindable(fromInclusive))
                .param("to", bindable(toExclusive))
                .query((resultSet, rowNumber) -> new DailyTaskCount(
                        resultSet.getObject("bucket_date", LocalDate.class),
                        resultSet.getLong("tasks"),
                        resultSet.getLong("succeeded"),
                        resultSet.getLong("failed"),
                        resultSet.getLong("cancelled"),
                        resultSet.getLong("retrying"),
                        resultSet.getLong("media_tasks")))
                .list();
    }

    @Override
    public long spentMinor(Id walletId, Instant fromInclusive, Instant toExclusive) {
        Validate.notNull(walletId, "walletId");
        return jdbc.sql("""
                        select coalesce(sum(amount_minor), 0) from wallet_ledger
                        where wallet_id = :walletId and state in ('RESERVED', 'SETTLED')
                          and created_at >= :from and created_at < :to
                        """)
                .param("walletId", UUID.fromString(walletId.value()))
                .param("from", bindable(fromInclusive))
                .param("to", bindable(toExclusive))
                .query(Long.class)
                .single();
    }

    private TaskTotals taskTotals(Instant fromInclusive, Instant toExclusive) {
        return jdbc.sql("""
                        select count(*) as tasks,
                               count(*) filter (where status = 'SUCCEEDED') as succeeded,
                               count(*) filter (where status = 'FAILED') as failed,
                               count(*) filter (where status = 'CANCELLED') as cancelled,
                               count(*) filter (where status = 'RETRYING') as retrying,
                               count(*) filter (where lower(btrim(options ->> 'kind')) = 'media') as media_tasks
                        from tasks
                        where created_at >= :from and created_at < :to
                        """)
                .param("from", bindable(fromInclusive))
                .param("to", bindable(toExclusive))
                .query((resultSet, rowNumber) -> new TaskTotals(
                        resultSet.getLong("tasks"),
                        resultSet.getLong("succeeded"),
                        resultSet.getLong("failed"),
                        resultSet.getLong("cancelled"),
                        resultSet.getLong("retrying"),
                        resultSet.getLong("media_tasks")))
                .single();
    }

    private LedgerTotals ledgerTotals(Id walletId, Instant fromInclusive, Instant toExclusive) {
        Validate.notNull(walletId, "walletId");
        return jdbc.sql("""
                        select coalesce(sum(amount_minor) filter (where state = 'RESERVED'), 0) as reserved_minor,
                               coalesce(sum(amount_minor) filter (where state = 'SETTLED'), 0) as settled_minor,
                               coalesce(sum(amount_minor) filter (where state = 'RELEASED'), 0) as released_minor
                        from wallet_ledger
                        where wallet_id = :walletId and created_at >= :from and created_at < :to
                        """)
                .param("walletId", UUID.fromString(walletId.value()))
                .param("from", bindable(fromInclusive))
                .param("to", bindable(toExclusive))
                .query((resultSet, rowNumber) -> new LedgerTotals(
                        resultSet.getLong("reserved_minor"),
                        resultSet.getLong("settled_minor"),
                        resultSet.getLong("released_minor")))
                .single();
    }

    private static OffsetDateTime bindable(Instant instant) {
        return Validate.notNull(instant, "instant").atOffset(ZoneOffset.UTC);
    }

    private record TaskTotals(long tasks, long succeeded, long failed, long cancelled, long retrying,
                              long mediaTasks) {
    }

    private record LedgerTotals(long reservedMinor, long settledMinor, long releasedMinor) {
    }
}
