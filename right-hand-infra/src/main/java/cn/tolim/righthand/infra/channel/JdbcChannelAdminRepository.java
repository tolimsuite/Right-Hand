package cn.tolim.righthand.infra.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.ChannelConfiguration;
import cn.tolim.righthand.domain.channel.ChannelConfigurationRepository;
import cn.tolim.righthand.domain.channel.ChannelModelConfiguration;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class JdbcChannelAdminRepository implements ChannelConfigurationRepository {

    private static final String SELECT_CONFIGURATION = """
            select c.channel_id, c.name, c.enabled, m.model_id, m.capability, m.base_url, m.api_key_ciphertext
            from channels c
            join channel_models m on m.channel_id = c.channel_id
            """;

    private final JdbcClient jdbc;

    public JdbcChannelAdminRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public List<ChannelConfiguration> list() {
        List<ConfigurationRow> rows = jdbc.sql(SELECT_CONFIGURATION + " order by c.name, m.priority desc, m.model_id")
                .query((resultSet, rowNumber) -> mapRow(resultSet))
                .list();
        return groupRows(rows);
    }

    @Override
    public Optional<ChannelConfiguration> find(Id channelId) {
        Validate.notNull(channelId, "channelId");
        return single(SELECT_CONFIGURATION + " where c.channel_id = :channelId order by m.model_id", channelId);
    }

    @Override
    public Optional<ChannelConfiguration> findByName(String name) {
        Validate.notBlank(name, "name");
        List<ConfigurationRow> rows = jdbc.sql(SELECT_CONFIGURATION + " where c.name = :name order by m.model_id")
                .param("name", name)
                .query((resultSet, rowNumber) -> mapRow(resultSet))
                .list();
        List<ChannelConfiguration> found = groupRows(rows);
        return found.isEmpty() ? Optional.empty() : Optional.of(found.getFirst());
    }

    @Override
    public void save(ChannelConfiguration channel) {
        Validate.notNull(channel, "channel");
        UUID channelId = UUID.fromString(channel.channelId().value());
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
        List<String> modelIds = channel.models().stream().map(ChannelModelConfiguration::modelId).toList();
        jdbc.sql("delete from channel_models where channel_id = :channelId and model_id not in (:modelIds)")
                .param("channelId", channelId)
                .param("modelIds", modelIds)
                .update();
        for (ChannelModelConfiguration model : channel.models()) {
            jdbc.sql("""
                            insert into channel_models (channel_model_id, channel_id, model_id, capability, base_url,
                                                        api_key_ciphertext)
                            values (:channelModelId, :channelId, :modelId, :capability, :baseUrl, :apiKeyCiphertext)
                            on conflict (channel_id, model_id) do update
                            set capability = excluded.capability, base_url = excluded.base_url,
                                api_key_ciphertext = coalesce(excluded.api_key_ciphertext,
                                                              channel_models.api_key_ciphertext),
                                enabled = true
                            """)
                    .param("channelModelId", UUID.randomUUID())
                    .param("channelId", channelId)
                    .param("modelId", model.modelId())
                    .param("capability", model.capability().code())
                    .param("baseUrl", model.baseUrl())
                    .param("apiKeyCiphertext", model.apiKeyCiphertext())
                    .update();
        }
    }

    @Override
    public void delete(Id channelId) {
        Validate.notNull(channelId, "channelId");
        UUID id = UUID.fromString(channelId.value());
        jdbc.sql("delete from channel_models where channel_id = :channelId").param("channelId", id).update();
        jdbc.sql("delete from channels where channel_id = :channelId").param("channelId", id).update();
    }

    private Optional<ChannelConfiguration> single(String sql, Id channelId) {
        List<ConfigurationRow> rows = jdbc.sql(sql)
                .param("channelId", UUID.fromString(channelId.value()))
                .query((resultSet, rowNumber) -> mapRow(resultSet))
                .list();
        List<ChannelConfiguration> found = groupRows(rows);
        return found.isEmpty() ? Optional.empty() : Optional.of(found.getFirst());
    }

    static ConfigurationRow mapRow(ResultSet resultSet) throws SQLException {
        return new ConfigurationRow(Id.of(resultSet.getString("channel_id")), resultSet.getString("name"),
                resultSet.getBoolean("enabled"), new ChannelModelConfiguration(resultSet.getString("model_id"),
                ChannelCapability.fromCode(resultSet.getString("capability")),
                resultSet.getString("base_url"), resultSet.getString("api_key_ciphertext")));
    }

    static List<ChannelConfiguration> groupRows(List<ConfigurationRow> rows) {
        Map<Id, ChannelConfiguration> grouped = new LinkedHashMap<>();
        for (ConfigurationRow row : rows) {
            ChannelConfiguration current = grouped.get(row.channelId());
            if (current == null) {
                grouped.put(row.channelId(), new ChannelConfiguration(row.channelId(), row.name(), row.enabled(),
                        List.of(row.model())));
            } else {
                List<ChannelModelConfiguration> models = new ArrayList<>(current.models());
                models.add(row.model());
                grouped.put(row.channelId(), new ChannelConfiguration(row.channelId(), row.name(), row.enabled(),
                        models));
            }
        }
        return List.copyOf(grouped.values());
    }

    record ConfigurationRow(Id channelId, String name, boolean enabled, ChannelModelConfiguration model) {
    }
}
