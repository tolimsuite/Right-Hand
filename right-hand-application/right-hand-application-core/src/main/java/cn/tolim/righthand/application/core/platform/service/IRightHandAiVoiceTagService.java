package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceTag;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandAiVoiceTagService extends IService<RightHandAiVoiceTag> {
    RightHandAiVoiceTag selectRightHandAiVoiceTagById(Long id);

    List<RightHandAiVoiceTag> selectRightHandAiVoiceTagList(RightHandAiVoiceTag query);

    int insertRightHandAiVoiceTag(RightHandAiVoiceTag voiceTag);

    int updateRightHandAiVoiceTag(RightHandAiVoiceTag voiceTag);

    int deleteRightHandAiVoiceTagByIds(Long[] ids);

    int deleteRightHandAiVoiceTagById(Long id);
}
