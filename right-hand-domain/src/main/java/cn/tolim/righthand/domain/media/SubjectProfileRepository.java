package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface SubjectProfileRepository {

    void save(SubjectProfile profile);

    Optional<SubjectProfile> findById(Id subjectProfileId);

    List<SubjectProfile> findAll(int limit, int offset);

    long count();

    boolean delete(Id subjectProfileId);
}
