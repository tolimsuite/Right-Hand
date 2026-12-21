package cn.tolim.righthand.application.core.runtime.service;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.core.domain.SysOperLog;
import cn.tolim.righthand.core.service.ISysOperLogService;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.enums.OperatorType;
import java.util.Date;
import org.springframework.stereotype.Component;

@Component
public class RuntimeAgentAdminAudit {
    private final ISysOperLogService operLogService;

    public RuntimeAgentAdminAudit(ISysOperLogService operLogService) {
        this.operLogService = operLogService;
    }

    public void record(String action, Long agentId, Long versionId, String actor) {
        SysOperLog log = new SysOperLog();
        log.setTitle("Runtime Agent版本治理");
        log.setBusinessType(BusinessType.UPDATE.ordinal());
        log.setMethod("RuntimeAgentAdminService#" + action);
        log.setRequestMethod("POST");
        log.setOperatorType(OperatorType.MANAGE.ordinal());
        log.setOperName(actor);
        log.setOperUrl(API_PATH + "/runtime-agent/" + action);
        log.setOperParam("{\"action\":\"" + action + "\",\"agentId\":\"" + agentId
                + "\",\"versionId\":" + (versionId == null ? "null" : "\"" + versionId + "\"")
                + ",\"contentLogged\":false}");
        log.setJsonResult("{\"success\":true}");
        log.setStatus(0);
        log.setOperTime(new Date());
        log.setCostTime(0L);
        operLogService.insertOperlog(log);
    }
}
