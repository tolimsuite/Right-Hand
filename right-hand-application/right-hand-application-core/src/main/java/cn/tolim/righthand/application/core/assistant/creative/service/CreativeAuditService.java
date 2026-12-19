package cn.tolim.righthand.application.core.assistant.creative.service;

import cn.tolim.righthand.application.core.assistant.creative.dto.CreativeAuditRequests;
import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;

public interface CreativeAuditService {
    Long markCoverage(CreativeAuditRequests.CoverageMark request, RuntimeLease runLease, RuntimeLease stepLease);

    Long recordReview(CreativeAuditRequests.ReviewRecord request, RuntimeLease runLease, RuntimeLease stepLease);
}
