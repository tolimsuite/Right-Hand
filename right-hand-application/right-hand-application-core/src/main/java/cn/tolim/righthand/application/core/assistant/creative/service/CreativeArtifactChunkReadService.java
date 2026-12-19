package cn.tolim.righthand.application.core.assistant.creative.service;

import cn.tolim.righthand.application.core.assistant.creative.dto.CreativeAuditRequests;
import cn.tolim.righthand.application.core.assistant.creative.vo.CreativeViews;
import cn.tolim.righthand.application.core.runtime.tool.RuntimeToolPreparedInvocation;

public interface CreativeArtifactChunkReadService {
    CreativeViews.ArtifactChunkPage read(
            RuntimeToolPreparedInvocation invocation, CreativeAuditRequests.ArtifactChunkRead request);
}
