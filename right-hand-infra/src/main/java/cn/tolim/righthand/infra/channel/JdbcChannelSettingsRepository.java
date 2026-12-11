package cn.tolim.righthand.infra.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import cn.tolim.righthand.domain.channel.ChannelSettingsRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public final class JdbcChannelSettingsRepository implements ChannelSettingsRepository {

    private final JdbcClient jdbc;

    public JdbcChannelSettingsRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public List<ChannelModelSettings> findEnabledModels() {
        return jdbc.sql("""
                        select c.channel_id, c.name, m.model_id, m.capability, m.base_url, m.api_key_ciphertext
                        from channels c
                        join channel_models m on m.channel_id = c.channel_id
                        where c.enabled and m.enabled
                        order by c.name, m.priority desc, m.model_id
                        """)
                .query((resultSet, rowNumber) -> mapSettings(resultSet))
                .list();
    }

    static ChannelModelSettings mapSettings(ResultSet resultSet) throws SQLException {
        return new ChannelModelSettings(
                Id.of(resultSet.getString("channel_id")),
                resultSet.getString("name"),
                resultSet.getString("model_id"),
                ChannelCapability.fromCode(resultSet.getString("capability")),
                resultSet.getString("base_url"),
                resultSet.getString("api_key_ciphertext"));
    }
}
