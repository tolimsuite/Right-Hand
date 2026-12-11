package cn.tolim.righthand.domain.media;

import cn.tolim.righthand.communal.id.Id;

import java.util.List;
import java.util.Optional;

public interface VoiceProfileRepository {

    void save(VoiceProfile profile);

    Optional<VoiceProfile> findById(Id voiceProfileId);

    List<VoiceProfile> findAll(int limit, int offset);

    long count();

    boolean delete(Id voiceProfileId);
}
