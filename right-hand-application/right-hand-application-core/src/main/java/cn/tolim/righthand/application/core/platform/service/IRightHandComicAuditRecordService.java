package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicAuditRecord;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandComicAuditRecordService extends IService<RightHandComicAuditRecord> {
    List<RightHandComicAuditRecord> selectAuditRecordList(RightHandComicAuditRecord query);

    int saveAuditRecord(
            String targetType,
            Long targetId,
            Long ownerUserId,
            Integer action,
            Integer beforeStatus,
            Integer afterStatus,
            String auditReason,
            String operator);
}
