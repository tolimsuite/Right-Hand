package cn.tolim.righthand.infra.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.media.SubjectProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JdbcSubjectProfileRepositoryTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcSubjectProfileRepository repository = new JdbcSubjectProfileRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void saveWritesTheProfileAndItsOrderedReferences() {
        when(spec.update()).thenReturn(1);
        Id subjectProfileId = Id.generate();
        Id first = Id.generate();
        Id second = Id.generate();

        repository.save(new SubjectProfile(subjectProfileId, "Hero", "A recurring hero", List.of(first, second),
                CREATED_AT));

        verify(jdbc).sql(contains("insert into subject_profiles"));
        verify(jdbc, times(2)).sql(contains("insert into subject_profile_assets"));
        verify(spec, times(3)).param("subjectProfileId", UUID.fromString(subjectProfileId.value()));
        verify(spec).param("name", "Hero");
        verify(spec).param("description", "A recurring hero");
        verify(spec).param("createdAt", CREATED_AT.atOffset(ZoneOffset.UTC));
        verify(spec).param("assetId", UUID.fromString(first.value()));
        verify(spec).param("assetId", UUID.fromString(second.value()));
        verify(spec).param("position", 0);
        verify(spec).param("position", 1);
    }

    @Test
    void saveBindsNullForAnAbsentDescription() {
        when(spec.update()).thenReturn(1);

        repository.save(new SubjectProfile(Id.generate(), "Hero", null, List.of(), CREATED_AT));

        verify(spec).param("description", null);
        verify(jdbc, never()).sql(contains("insert into subject_profile_assets"));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByIdReturnsTheMappedProfile() {
        SubjectProfile profile = profile();
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.optional()).thenReturn(Optional.of(profile));

        assertEquals(Optional.of(profile), repository.findById(profile.subjectProfileId()));
        verify(spec).param("subjectProfileId", UUID.fromString(profile.subjectProfileId().value()));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findAllBindsPaginationAndOrdersNewestFirst() {
        SubjectProfile profile = profile();
        JdbcClient.MappedQuerySpec query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.list()).thenReturn(List.of(profile));

        assertEquals(List.of(profile), repository.findAll(20, 40));

        verify(jdbc).sql(contains("order by created_at desc, subject_profile_id desc limit :limit offset :offset"));
        verify(spec).param("limit", 20);
        verify(spec).param("offset", 40);
    }

    @Test
    void findAllRejectsOutOfRangePagination() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findAll(0, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> repository.findAll(10, -1)).errorCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void countReturnsTheStoredRowCount() {
        JdbcClient.MappedQuerySpec count = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(count).when(spec).query(Long.class);
        when(count.single()).thenReturn(2L);

        assertEquals(2, repository.count());
        verify(jdbc).sql(contains("select count(*) from subject_profiles"));
    }

    @Test
    void deleteReportsWhetherARowWasRemoved() {
        when(spec.update()).thenReturn(1, 0);
        Id subjectProfileId = Id.generate();

        assertTrue(repository.delete(subjectProfileId));
        assertFalse(repository.delete(subjectProfileId));

        verify(jdbc, times(2))
                .sql(contains("delete from subject_profiles where subject_profile_id = :subjectProfileId"));
        verify(spec, times(2)).param("subjectProfileId", UUID.fromString(subjectProfileId.value()));
    }

    @Test
    void mapProfileReadsEveryColumn() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id subjectProfileId = Id.generate();
        Id assetId = Id.generate();
        when(resultSet.getString("subject_profile_id")).thenReturn(subjectProfileId.value());
        when(resultSet.getString("name")).thenReturn("Hero");
        when(resultSet.getString("description")).thenReturn("A recurring hero");
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));

        SubjectProfile profile = JdbcSubjectProfileRepository.mapProfile(resultSet, List.of(assetId));

        assertEquals(subjectProfileId, profile.subjectProfileId());
        assertEquals("Hero", profile.name());
        assertEquals("A recurring hero", profile.description());
        assertEquals(List.of(assetId), profile.assetIds());
        assertEquals(CREATED_AT, profile.createdAt());
    }

    private static SubjectProfile profile() {
        return new SubjectProfile(Id.generate(), "Hero", null, List.of(Id.generate()), CREATED_AT);
    }
}
