package cn.tolim.righthand.infra.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.ChannelInvocation;
import cn.tolim.righthand.domain.channel.ChannelInvocationRepository;
import cn.tolim.righthand.domain.channel.ChannelInvocationSummary;
import cn.tolim.righthand.domain.channel.ChannelInvocationUsage;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

public final class JdbcChannelInvocationRepository implements ChannelInvocationRepository {

    private final JdbcClient jdbc;

    public JdbcChannelInvocationRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public void record(ChannelInvocation invocation) {
        Validate.notNull(invocation, "invocation");
        jdbc.sql("""
                        insert into channel_invocations (id, channel_name, model_id, capability, task_id, success,
                                                         latency_ms, error_code, created_at)
                        values (:id, :channelName, :modelId, :capability, :taskId, :success, :latencyMs,
                                :errorCode, :createdAt)
                        """)
                .param("id", UUID.fromString(invocation.invocationId().value()))
                .param("channelName", invocation.channelName())
                .param("modelId", invocation.modelId())
                .param("capability", invocation.capability().code())
                .param("taskId", UUID.fromString(invocation.taskId().value()))
                .param("success", invocation.success())
                .param("latencyMs", invocation.latencyMs())
                .param("errorCode", invocation.errorCode())
                .param("createdAt", invocation.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public List<ChannelInvocationSummary> channelSummary(Instant since) {
        Validate.notNull(since, "since");
        return jdbc.sql("""
                        select channel_name, model_id,
                               count(*) as invocations,
                               count(*) filter (where success) as successes,
                               count(*) filter (where not success) as failures,
                               cast(round(coalesce(avg(latency_ms), 0)) as bigint) as average_latency_ms,
                               max(created_at) filter (where success) as last_success_at,
                               max(created_at) filter (where not success) as last_failure_at
                        from channel_invocations
                        where created_at >= :since
                        group by channel_name, model_id
                        order by channel_name, model_id
                        """)
                .param("since", since.atOffset(ZoneOffset.UTC))
                .query((resultSet, rowNumber) -> mapSummary(resultSet))
                .list();
    }

    @Override
    public List<ChannelInvocationUsage> capabilityUsage(Instant since) {
        Validate.notNull(since, "since");
        return jdbc.sql("""
                        select channel_name, capability,
                               count(*) as invocations,
                               count(*) filter (where success) as successes,
                               count(*) filter (where not success) as failures,
                               cast(round(coalesce(avg(latency_ms), 0)) as bigint) as average_latency_ms
                        from channel_invocations
                        where created_at >= :since
                        group by channel_name, capability
                        order by channel_name, capability
                        """)
                .param("since", since.atOffset(ZoneOffset.UTC))
                .query((resultSet, rowNumber) -> mapUsage(resultSet))
                .list();
    }

    static ChannelInvocationSummary mapSummary(ResultSet resultSet) throws SQLException {
        return new ChannelInvocationSummary(resultSet.getString("channel_name"),
                resultSet.getString("model_id"), resultSet.getLong("invocations"),
                resultSet.getLong("successes"), resultSet.getLong("failures"),
                resultSet.getLong("average_latency_ms"),
                instant(resultSet, "last_success_at"), instant(resultSet, "last_failure_at"));
    }

    static ChannelInvocationUsage mapUsage(ResultSet resultSet) throws SQLException {
        return new ChannelInvocationUsage(resultSet.getString("channel_name"),
                ChannelCapability.fromCode(resultSet.getString("capability")),
                resultSet.getLong("invocations"), resultSet.getLong("successes"),
                resultSet.getLong("failures"), resultSet.getLong("average_latency_ms"));
    }

    private static Instant instant(ResultSet resultSet, String column) throws SQLException {
        OffsetDateTime value = resultSet.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
