package cn.tolim.righthand.application.core.assistant.admin;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.core.domain.SysOperLog;
import cn.tolim.righthand.core.service.ISysOperLogService;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.enums.OperatorType;
import java.util.Date;
import org.springframework.stereotype.Component;

@Component
public class AssistantSensitiveReadAudit {
    private final ISysOperLogService operLogService;

    public AssistantSensitiveReadAudit(ISysOperLogService operLogService) {
        this.operLogService = operLogService;
    }

    public void record(String targetType, Long targetId) {
        SysOperLog log = new SysOperLog();
        log.setTitle("Assistant敏感详情读取");
        log.setBusinessType(BusinessType.OTHER.ordinal());
        log.setMethod("AssistantAdminQueryService#get" + targetType + "Detail");
        log.setRequestMethod("POST");
        log.setOperatorType(OperatorType.MANAGE.ordinal());
        log.setOperName(SecurityUtils.getUsername());
        log.setOperUrl(API_PATH + "/assistant/admin/" + targetType.toLowerCase() + "/detail");
        log.setOperParam("{\"targetType\":\"" + targetType + "\",\"targetId\":\"" + targetId + "\",\"redacted\":true}");
        log.setJsonResult("{\"detailReturned\":true,\"payloadLogged\":false}");
        log.setStatus(0);
        log.setOperTime(new Date());
        log.setCostTime(0L);
        operLogService.insertOperlog(log);
    }
}
