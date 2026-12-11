package cn.tolim.righthand.infra.billing;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.billing.BillingLimit;
import cn.tolim.righthand.domain.billing.BillingLimitRepository;
import cn.tolim.righthand.domain.billing.BillingPeriod;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

public final class JdbcBillingLimitRepository implements BillingLimitRepository {

    private static final String COLUMNS = "limit_id, wallet_id, period, amount, created_at, updated_at";

    private final JdbcClient jdbc;

    public JdbcBillingLimitRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public List<BillingLimit> findByWallet(Id walletId) {
        Validate.notNull(walletId, "walletId");
        return jdbc.sql("select " + COLUMNS + " from billing_limits where wallet_id = :walletId order by period")
                .param("walletId", UUID.fromString(walletId.value()))
                .query((resultSet, rowNumber) -> mapLimit(resultSet))
                .list();
    }

    @Override
    public void upsert(BillingLimit limit) {
        Validate.notNull(limit, "limit");
        jdbc.sql("insert into billing_limits (limit_id, wallet_id, period, amount, created_at, updated_at)"
                        + " values (:limitId, :walletId, :period, :amount, :createdAt, :updatedAt)"
                        + " on conflict (wallet_id, period) do update"
                        + " set amount = excluded.amount, updated_at = excluded.updated_at")
                .param("limitId", UUID.fromString(limit.limitId().value()))
                .param("walletId", UUID.fromString(limit.walletId().value()))
                .param("period", limit.period().name())
                .param("amount", limit.amount())
                .param("createdAt", limit.createdAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", limit.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    static BillingLimit mapLimit(ResultSet resultSet) throws SQLException {
        return new BillingLimit(
                Id.of(resultSet.getString("limit_id")),
                Id.of(resultSet.getString("wallet_id")),
                BillingPeriod.fromWire(resultSet.getString("period")),
                resultSet.getBigDecimal("amount"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant(),
                resultSet.getObject("updated_at", OffsetDateTime.class).toInstant());
    }
}
