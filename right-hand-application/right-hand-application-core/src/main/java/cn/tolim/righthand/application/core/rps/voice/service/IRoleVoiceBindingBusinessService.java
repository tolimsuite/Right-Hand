package cn.tolim.righthand.application.core.rps.voice.service;

import cn.tolim.righthand.application.core.rps.voice.dto.RoleVoiceBindRequest;
import cn.tolim.righthand.application.core.rps.voice.vo.RoleVoiceBindingVO;
import java.util.Collection;
import java.util.Map;

public interface IRoleVoiceBindingBusinessService {
    RoleVoiceBindingVO bindVoice(RoleVoiceBindRequest request, Long userId);

    void unbindVoice(Long assetId, Long userId);

    RoleVoiceBindingVO queryByAssetId(Long assetId, Long userId);

    Map<Long, RoleVoiceBindingVO> queryByAssetIds(Collection<Long> assetIds, Long userId);
}
