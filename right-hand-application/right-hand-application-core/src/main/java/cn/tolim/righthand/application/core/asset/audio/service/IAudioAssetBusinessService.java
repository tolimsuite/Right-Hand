package cn.tolim.righthand.application.core.asset.audio.service;

import cn.tolim.righthand.application.core.asset.audio.dto.AudioAssetDeleteRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.AudioAssetListRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.AudioAssetRenameRequest;
import cn.tolim.righthand.application.core.asset.audio.vo.AudioAssetVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import com.baomidou.mybatisplus.core.metadata.IPage;
import java.util.List;

public interface IAudioAssetBusinessService {

    IPage<AudioAssetVO> listForClient(AudioAssetListRequest request, Long userId);

    IPage<AudioAssetVO> listForAdmin(AudioAssetListRequest request);

    AudioAssetVO getDetailForClient(Long id, Long userId);

    AudioAssetVO getDetailForAdmin(Long id);

    void renameForClient(AudioAssetRenameRequest request, Long userId);

    void deleteForClient(AudioAssetDeleteRequest request, Long userId);

    void deleteForAdmin(Long[] ids);

    List<RightHandAudioAsset> listEntitiesForExport(AudioAssetListRequest request);
}
