package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandGenRecordService extends IService<RightHandGenRecord> {
    public RightHandGenRecord selectRightHandGenRecordById(Long id);

    public List<RightHandGenRecord> selectRightHandGenRecordList(RightHandGenRecord rightHandGenRecord);

    public int insertRightHandGenRecord(RightHandGenRecord rightHandGenRecord);

    public int updateRightHandGenRecord(RightHandGenRecord rightHandGenRecord);

    public int deleteRightHandGenRecordByIds(Long[] ids);

    public int deleteRightHandGenRecordById(Long id);
}
