package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandAudioAssetService extends IService<RightHandAudioAsset> {
    RightHandAudioAsset selectRightHandAudioAssetById(Long id);

    List<RightHandAudioAsset> selectRightHandAudioAssetList(RightHandAudioAsset rightHandAudioAsset);

    int insertRightHandAudioAsset(RightHandAudioAsset rightHandAudioAsset);

    int updateRightHandAudioAsset(RightHandAudioAsset rightHandAudioAsset);

    int deleteRightHandAudioAssetByIds(Long[] ids);

    int deleteRightHandAudioAssetById(Long id);

    RightHandAudioAsset selectByAudioRecordId(Long audioRecordId);
}
