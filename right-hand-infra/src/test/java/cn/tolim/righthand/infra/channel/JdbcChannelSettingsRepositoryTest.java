package cn.tolim.righthand.infra.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.ChannelModelSettings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JdbcChannelSettingsRepositoryTest {

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcChannelSettingsRepository repository = new JdbcChannelSettingsRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
    }

    @Test
    void mapSettingsReadsRow() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id channelId = Id.generate();
        when(resultSet.getString("channel_id")).thenReturn(channelId.value());
        when(resultSet.getString("name")).thenReturn("openai");
        when(resultSet.getString("model_id")).thenReturn("chat-1");
        when(resultSet.getString("capability")).thenReturn("llm");
        when(resultSet.getString("base_url")).thenReturn("http://localhost:1/v1");
        when(resultSet.getString("api_key_ciphertext")).thenReturn("cipher-1");

        ChannelModelSettings settings = JdbcChannelSettingsRepository.mapSettings(resultSet);
        assertEquals(new ChannelModelSettings(channelId, "openai", "chat-1", ChannelCapability.LLM,
                "http://localhost:1/v1", "cipher-1"), settings);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findEnabledModelsReturnsQueryResults() {
        ChannelModelSettings settings = new ChannelModelSettings(Id.generate(), "openai", "chat-1",
                ChannelCapability.LLM, "http://localhost:1/v1", "cipher-1");
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.list()).thenReturn(List.of(settings));
        assertEquals(List.of(settings), repository.findEnabledModels());
    }
}
