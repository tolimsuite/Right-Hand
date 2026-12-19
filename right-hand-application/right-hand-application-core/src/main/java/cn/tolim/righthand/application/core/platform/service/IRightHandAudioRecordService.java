package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandAudioRecordService extends IService<RightHandAudioRecord> {
    RightHandAudioRecord selectRightHandAudioRecordById(Long id);

    List<RightHandAudioRecord> selectRightHandAudioRecordList(RightHandAudioRecord rightHandAudioRecord);

    int insertRightHandAudioRecord(RightHandAudioRecord rightHandAudioRecord);

    int updateRightHandAudioRecord(RightHandAudioRecord rightHandAudioRecord);

    int deleteRightHandAudioRecordByIds(Long[] ids);

    int deleteRightHandAudioRecordById(Long id);
}
