package cn.tolim.righthand.infra.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.ChannelConfiguration;
import cn.tolim.righthand.domain.channel.ChannelModelConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcChannelAdminRepositoryTest {

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcChannelAdminRepository repository = new JdbcChannelAdminRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void listGroupsTheModelsByChannel() {
        Id channelId = Id.generate();
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        ChannelModelConfiguration image = new ChannelModelConfiguration("gpt-image-1", ChannelCapability.IMAGE,
                "http://localhost:1/v1", "cipher-1");
        ChannelModelConfiguration video = new ChannelModelConfiguration("veo-1", ChannelCapability.VIDEO,
                "http://localhost:1/v1", "cipher-2");
        when(query.list()).thenReturn(List.of(
                new JdbcChannelAdminRepository.ConfigurationRow(channelId, "openai", true, image),
                new JdbcChannelAdminRepository.ConfigurationRow(channelId, "openai", true, video)));

        List<ChannelConfiguration> channels = repository.list();

        assertEquals(List.of(new ChannelConfiguration(channelId, "openai", true, List.of(image, video))), channels);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findQueriesByTheChannelIdentifier() {
        Id channelId = Id.generate();
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        ChannelModelConfiguration image = new ChannelModelConfiguration("gpt-image-1", ChannelCapability.IMAGE,
                "http://localhost:1/v1", "cipher-1");
        when(query.list()).thenReturn(List.of(
                new JdbcChannelAdminRepository.ConfigurationRow(channelId, "openai", false, image)));

        ChannelConfiguration channel = repository.find(channelId).orElseThrow();

        assertEquals(channelId, channel.channelId());
        assertEquals(List.of(image), channel.models());
        verify(spec, atLeastOnce()).param("channelId", UUID.fromString(channelId.value()));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findReturnsEmptyWhenNoModelRowMatches() {
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.list()).thenReturn(List.of());

        assertTrue(repository.find(Id.generate()).isEmpty());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByNameQueriesByTheUniqueName() {
        Id channelId = Id.generate();
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.list()).thenReturn(List.of(new JdbcChannelAdminRepository.ConfigurationRow(channelId, "openai",
                true, new ChannelModelConfiguration("gpt-image-1", ChannelCapability.IMAGE, null, null))));

        ChannelConfiguration channel = repository.findByName("openai").orElseThrow();

        assertEquals(channelId, channel.channelId());
        verify(spec).param("name", "openai");
    }

    @Test
    void saveUpsertsTheChannelAndEveryModelSetting() {
        when(spec.update()).thenReturn(1);
        Id channelId = Id.generate();
        ChannelConfiguration channel = new ChannelConfiguration(channelId, "openai", true, List.of(
                new ChannelModelConfiguration("gpt-image-1", ChannelCapability.IMAGE, "http://localhost:1/v1",
                        "cipher-1"),
                new ChannelModelConfiguration("veo-1", ChannelCapability.VIDEO, "http://localhost:1/v1", "cipher-2")));

        repository.save(channel);

        verify(spec, times(4)).update();
        verify(spec).param("name", "openai");
        verify(spec).param("enabled", true);
        verify(spec).param("modelIds", List.of("gpt-image-1", "veo-1"));
        verify(spec, times(2)).param("baseUrl", "http://localhost:1/v1");
        verify(spec).param("apiKeyCiphertext", "cipher-2");
        verify(spec).param("capability", "video");
    }

    @Test
    void deleteRemovesTheModelsBeforeTheChannel() {
        when(spec.update()).thenReturn(1);
        Id channelId = Id.generate();

        repository.delete(channelId);

        verify(spec, times(2)).update();
        verify(spec, times(2)).param("channelId", UUID.fromString(channelId.value()));
    }

    @Test
    void mapRowReadsTheJoinedModelColumns() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id channelId = Id.generate();
        when(resultSet.getString("channel_id")).thenReturn(channelId.value());
        when(resultSet.getString("name")).thenReturn("openai");
        when(resultSet.getBoolean("enabled")).thenReturn(true);
        when(resultSet.getString("model_id")).thenReturn("gpt-image-1");
        when(resultSet.getString("capability")).thenReturn("image");
        when(resultSet.getString("base_url")).thenReturn("http://localhost:1/v1");
        when(resultSet.getString("api_key_ciphertext")).thenReturn("cipher-1");

        JdbcChannelAdminRepository.ConfigurationRow row = JdbcChannelAdminRepository.mapRow(resultSet);

        assertEquals(channelId, row.channelId());
        assertEquals("openai", row.name());
        assertTrue(row.enabled());
        assertEquals(new ChannelModelConfiguration("gpt-image-1", ChannelCapability.IMAGE, "http://localhost:1/v1",
                "cipher-1"), row.model());
        assertEquals(List.of(new ChannelConfiguration(channelId, "openai", true, List.of(row.model()))),
                JdbcChannelAdminRepository.groupRows(List.of(row)));
    }

    @Test
    void mapRowReadsTheAudioSpeechCapability() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("channel_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("name")).thenReturn("openai-tts");
        when(resultSet.getBoolean("enabled")).thenReturn(true);
        when(resultSet.getString("model_id")).thenReturn("tts-1");
        when(resultSet.getString("capability")).thenReturn("audio");
        when(resultSet.getString("base_url")).thenReturn("http://localhost:1/v1");
        when(resultSet.getString("api_key_ciphertext")).thenReturn("cipher-1");

        JdbcChannelAdminRepository.ConfigurationRow row = JdbcChannelAdminRepository.mapRow(resultSet);

        assertEquals(ChannelCapability.AUDIO, row.model().capability());
        assertEquals("tts-1", row.model().modelId());
    }
}
