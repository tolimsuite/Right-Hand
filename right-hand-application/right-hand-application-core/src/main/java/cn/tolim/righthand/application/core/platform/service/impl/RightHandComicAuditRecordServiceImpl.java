package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAuditRecord;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicAuditRecordMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAuditRecordService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RightHandComicAuditRecordServiceImpl
        extends ServiceImpl<RightHandComicAuditRecordMapper, RightHandComicAuditRecord>
        implements IRightHandComicAuditRecordService {
    private static final String DEL_FLAG_NORMAL = "0";

    @Override
    public List<RightHandComicAuditRecord> selectAuditRecordList(RightHandComicAuditRecord query) {
        LambdaQueryWrapper<RightHandComicAuditRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandComicAuditRecord::getDelFlag, DEL_FLAG_NORMAL);
        if (query != null) {
            if (StrUtil.isNotBlank(query.getTargetType())) {
                wrapper.eq(RightHandComicAuditRecord::getTargetType, query.getTargetType());
            }
            if (query.getTargetId() != null) {
                wrapper.eq(RightHandComicAuditRecord::getTargetId, query.getTargetId());
            }
            if (query.getOwnerUserId() != null) {
                wrapper.eq(RightHandComicAuditRecord::getOwnerUserId, query.getOwnerUserId());
            }
            if (query.getAction() != null) {
                wrapper.eq(RightHandComicAuditRecord::getAction, query.getAction());
            }
        }
        wrapper.orderByDesc(RightHandComicAuditRecord::getCreateTime);
        return this.list(wrapper);
    }

    @Override
    public int saveAuditRecord(
            String targetType,
            Long targetId,
            Long ownerUserId,
            Integer action,
            Integer beforeStatus,
            Integer afterStatus,
            String auditReason,
            String operator) {
        RightHandComicAuditRecord record = new RightHandComicAuditRecord();
        record.setTargetType(targetType);
        record.setTargetId(targetId);
        record.setOwnerUserId(ownerUserId);
        record.setAction(action);
        record.setBeforeStatus(beforeStatus);
        record.setAfterStatus(afterStatus);
        record.setAuditReason(auditReason);
        record.setOperator(operator);
        record.setDelFlag(DEL_FLAG_NORMAL);
        record.setCreateBy(operator);
        record.setCreateTime(DateUtils.getNowDate());
        return this.save(record) ? 1 : 0;
    }
}
