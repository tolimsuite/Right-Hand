package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandAiVoiceLibraryService extends IService<RightHandAiVoiceLibrary> {
    RightHandAiVoiceLibrary selectRightHandAiVoiceLibraryById(Long id);

    List<RightHandAiVoiceLibrary> selectRightHandAiVoiceLibraryList(RightHandAiVoiceLibrary query);

    int insertRightHandAiVoiceLibrary(RightHandAiVoiceLibrary voiceLibrary);

    int updateRightHandAiVoiceLibrary(RightHandAiVoiceLibrary voiceLibrary);

    int deleteRightHandAiVoiceLibraryByIds(Long[] ids);

    int deleteRightHandAiVoiceLibraryById(Long id);
}
