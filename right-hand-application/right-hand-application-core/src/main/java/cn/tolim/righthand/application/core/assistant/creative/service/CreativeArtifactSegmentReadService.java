package cn.tolim.righthand.application.core.assistant.creative.service;

import cn.tolim.righthand.application.core.assistant.creative.dto.CreativeSegmentRequests;
import cn.tolim.righthand.application.core.assistant.creative.vo.CreativeSegmentViews;
import cn.tolim.righthand.application.core.runtime.tool.RuntimeToolInvocation;

public interface CreativeArtifactSegmentReadService {
    CreativeSegmentViews.ArtifactPage read(
            RuntimeToolInvocation invocation, CreativeSegmentRequests.ArtifactRead request);
}
