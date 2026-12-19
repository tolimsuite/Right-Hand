package cn.tolim.righthand.application.core.common.error.rule;

import cn.tolim.righthand.application.core.platform.domain.RightHandErrorLog;
import cn.tolim.righthand.application.core.platform.mapper.RightHandErrorLogMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RightHandErrorLogQueryService {

    private final RightHandErrorLogMapper errorLogMapper;

    public List<RightHandErrorLog> list(String providerCode, Boolean onlyUnmatched) {
        LambdaQueryWrapper<RightHandErrorLog> qw = new LambdaQueryWrapper<>();
        if (StringUtils.isNotBlank(providerCode)) {
            qw.eq(RightHandErrorLog::getProviderCode, providerCode);
        }
        if (Boolean.TRUE.equals(onlyUnmatched)) {
            qw.isNull(RightHandErrorLog::getMatchedRuleId);
        }
        qw.orderByDesc(RightHandErrorLog::getOccurrenceCount, RightHandErrorLog::getLastSeen);
        return errorLogMapper.selectList(qw);
    }

    public RightHandErrorLog get(Long id) {
        return errorLogMapper.selectById(id);
    }
}
