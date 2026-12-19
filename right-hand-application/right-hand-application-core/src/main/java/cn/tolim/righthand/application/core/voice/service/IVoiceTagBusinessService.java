package cn.tolim.righthand.application.core.voice.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceTag;
import cn.tolim.righthand.application.core.voice.dto.VoiceTagListRequest;
import cn.tolim.righthand.application.core.voice.dto.VoiceTagUpsertRequest;
import java.util.List;

public interface IVoiceTagBusinessService {
    List<RightHandAiVoiceTag> listVoiceTags(VoiceTagListRequest request);

    RightHandAiVoiceTag getVoiceTagDetail(Long id);

    Long createVoiceTag(VoiceTagUpsertRequest request);

    void updateVoiceTag(VoiceTagUpsertRequest request);

    void deleteVoiceTags(Long[] ids);

    List<RightHandAiVoiceTag> listActiveTagsByType(String tagType);

    List<String> findMissingTagCodes(String tagType, List<String> tagCodes);
}
