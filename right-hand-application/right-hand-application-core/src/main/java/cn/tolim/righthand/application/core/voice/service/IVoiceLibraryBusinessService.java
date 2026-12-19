package cn.tolim.righthand.application.core.voice.service;

import cn.tolim.righthand.application.core.voice.dto.VoiceLibraryListRequest;
import cn.tolim.righthand.application.core.voice.dto.VoiceLibraryStatusRequest;
import cn.tolim.righthand.application.core.voice.dto.VoiceLibraryUpsertRequest;
import cn.tolim.righthand.application.core.voice.vo.VoiceLibraryVO;
import cn.tolim.righthand.application.core.voice.vo.VoiceTagBundleVO;
import com.baomidou.mybatisplus.core.metadata.IPage;

public interface IVoiceLibraryBusinessService {
    IPage<VoiceLibraryVO> listForAdmin(VoiceLibraryListRequest request);

    IPage<VoiceLibraryVO> listForClient(VoiceLibraryListRequest request);

    VoiceLibraryVO getDetail(Long id);

    Long createVoice(VoiceLibraryUpsertRequest request);

    void updateVoice(VoiceLibraryUpsertRequest request);

    void updateVoiceStatus(VoiceLibraryStatusRequest request);

    void deleteVoices(Long[] ids);

    VoiceTagBundleVO buildTagBundle();
}
