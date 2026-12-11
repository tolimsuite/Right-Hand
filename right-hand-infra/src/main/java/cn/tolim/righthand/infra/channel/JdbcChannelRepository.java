package cn.tolim.righthand.infra.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelModel;
import cn.tolim.righthand.domain.channel.ChannelRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class JdbcChannelRepository implements ChannelRepository {

    private final JdbcClient jdbc;

    public JdbcChannelRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public Optional<Channel> findById(Id channelId) {
        Validate.notNull(channelId, "channelId");
        return jdbc.sql("select channel_id, name, enabled from channels where channel_id = :channelId")
                .param("channelId", UUID.fromString(channelId.value()))
                .query((resultSet, rowNumber) -> mapHeader(resultSet))
                .optional()
                .map(header -> new Channel(header.id(), header.name(), header.enabled(), models(header.id())));
    }

    @Override
    public List<Channel> findByCapability(ChannelCapability capability) {
        Validate.notNull(capability, "capability");
        List<CapabilityRow> rows = jdbc.sql("""
                        select c.channel_id, c.name, c.enabled, m.model_id, m.capability
                        from channels c
                        join channel_models m on m.channel_id = c.channel_id
                        where c.enabled and m.enabled and m.capability = :capability
                        order by c.name, m.model_id
                        """)
                .param("capability", capability.code())
                .query((resultSet, rowNumber) -> mapCapabilityRow(resultSet))
                .list();
        return groupRows(rows);
    }

    @Override
    public void save(Channel channel) {
        Validate.notNull(channel, "channel");
        UUID channelId = UUID.fromString(channel.id().value());
        jdbc.sql("""
                        insert into channels (channel_id, name, enabled, created_at, updated_at)
                        values (:channelId, :name, :enabled, now(), now())
                        on conflict (channel_id) do update
                        set name = excluded.name, enabled = excluded.enabled, updated_at = now()
                        """)
                .param("channelId", channelId)
                .param("name", channel.name())
                .param("enabled", channel.enabled())
                .update();
        List<String> modelIds = channel.models().stream().map(ChannelModel::modelId).toList();
        jdbc.sql("delete from channel_models where channel_id = :channelId and model_id not in (:modelIds)")
                .param("channelId", channelId)
                .param("modelIds", modelIds)
                .update();
        for (ChannelModel model : channel.models()) {
            jdbc.sql("""
                            insert into channel_models (channel_model_id, channel_id, model_id, capability)
                            values (:channelModelId, :channelId, :modelId, :capability)
                            on conflict (channel_id, model_id) do update
                            set capability = excluded.capability, enabled = true
                            """)
                    .param("channelModelId", UUID.randomUUID())
                    .param("channelId", channelId)
                    .param("modelId", model.modelId())
                    .param("capability", model.capability().code())
                    .update();
        }
    }

    private List<ChannelModel> models(Id channelId) {
        return jdbc.sql("""
                        select model_id, capability from channel_models
                        where channel_id = :channelId and enabled
                        order by model_id
                        """)
                .param("channelId", UUID.fromString(channelId.value()))
                .query((resultSet, rowNumber) -> mapModel(resultSet))
                .list();
    }

    static ChannelHeader mapHeader(ResultSet resultSet) throws SQLException {
        return new ChannelHeader(Id.of(resultSet.getString("channel_id")),
                resultSet.getString("name"), resultSet.getBoolean("enabled"));
    }

    static ChannelModel mapModel(ResultSet resultSet) throws SQLException {
        return new ChannelModel(resultSet.getString("model_id"),
                ChannelCapability.fromCode(resultSet.getString("capability")));
    }

    static CapabilityRow mapCapabilityRow(ResultSet resultSet) throws SQLException {
        return new CapabilityRow(Id.of(resultSet.getString("channel_id")), resultSet.getString("name"),
                resultSet.getBoolean("enabled"), mapModel(resultSet));
    }

    static List<Channel> groupRows(List<CapabilityRow> rows) {
        Map<Id, ChannelHeader> headers = new LinkedHashMap<>();
        Map<Id, List<ChannelModel>> modelsByChannel = new LinkedHashMap<>();
        for (CapabilityRow row : rows) {
            headers.putIfAbsent(row.channelId(), new ChannelHeader(row.channelId(), row.name(), row.enabled()));
            modelsByChannel.computeIfAbsent(row.channelId(), key -> new ArrayList<>()).add(row.model());
        }
        return headers.values().stream()
                .map(header -> new Channel(header.id(), header.name(), header.enabled(),
                        modelsByChannel.get(header.id())))
                .toList();
    }

    record ChannelHeader(Id id, String name, boolean enabled) {
    }

    record CapabilityRow(Id channelId, String name, boolean enabled, ChannelModel model) {
    }
}
