package cn.tolim.righthand.infra.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.Channel;
import cn.tolim.righthand.domain.channel.ChannelModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcChannelRepositoryTest {

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcChannelRepository repository = new JdbcChannelRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByIdLoadsHeaderAndModels() {
        Id channelId = Id.generate();
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.optional()).thenReturn(Optional.of(
                new JdbcChannelRepository.ChannelHeader(channelId, "openai", true)));
        when(query.list()).thenReturn(List.of(new ChannelModel("chat-1", ChannelCapability.LLM)));

        Channel channel = repository.findById(channelId).orElseThrow();
        assertEquals(channelId, channel.id());
        assertEquals("openai", channel.name());
        assertEquals(List.of(new ChannelModel("chat-1", ChannelCapability.LLM)), channel.models());
        verify(spec, atLeastOnce()).param("channelId", UUID.fromString(channelId.value()));
    }

    @Test
    void mapHeaderAndModelReadRows() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id channelId = Id.generate();
        when(resultSet.getString("channel_id")).thenReturn(channelId.value());
        when(resultSet.getString("name")).thenReturn("openai");
        when(resultSet.getBoolean("enabled")).thenReturn(true);
        when(resultSet.getString("model_id")).thenReturn("chat-1");
        when(resultSet.getString("capability")).thenReturn("llm");

        JdbcChannelRepository.ChannelHeader header = JdbcChannelRepository.mapHeader(resultSet);
        assertEquals(channelId, header.id());
        assertEquals(new ChannelModel("chat-1", ChannelCapability.LLM),
                JdbcChannelRepository.mapModel(resultSet));
        JdbcChannelRepository.CapabilityRow row = JdbcChannelRepository.mapCapabilityRow(resultSet);
        assertEquals(channelId, row.channelId());
    }

    @Test
    void groupRowsMergesChannelRows() {
        Id channelId = Id.generate();
        List<Channel> channels = JdbcChannelRepository.groupRows(List.of(
                new JdbcChannelRepository.CapabilityRow(channelId, "openai", true,
                        new ChannelModel("chat-1", ChannelCapability.LLM)),
                new JdbcChannelRepository.CapabilityRow(channelId, "openai", true,
                        new ChannelModel("chat-2", ChannelCapability.LLM))));
        assertEquals(1, channels.size());
        assertEquals(2, channels.getFirst().models().size());
    }

    @Test
    void saveUpsertsChannelAndModels() {
        when(spec.update()).thenReturn(1);
        Id channelId = Id.generate();
        Channel channel = new Channel(channelId, "openai", true, List.of(
                new ChannelModel("chat-1", ChannelCapability.LLM),
                new ChannelModel("image-1", ChannelCapability.IMAGE)));
        repository.save(channel);
        verify(spec, times(4)).update();
        verify(spec, atLeastOnce()).param("channelId", UUID.fromString(channelId.value()));
        verify(spec).param("name", "openai");
        verify(spec).param("modelIds", List.of("chat-1", "image-1"));
    }
}
