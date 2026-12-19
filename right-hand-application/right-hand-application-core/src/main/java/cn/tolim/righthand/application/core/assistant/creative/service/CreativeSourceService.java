package cn.tolim.righthand.application.core.assistant.creative.service;

import cn.tolim.righthand.application.core.assistant.creative.dto.CreativeRequests;
import cn.tolim.righthand.application.core.assistant.creative.vo.CreativeViews;
import cn.tolim.righthand.application.core.runtime.assistant.admission.RuntimeOperationSubmissionClaim;

public interface CreativeSourceService {
    CreativeViews.SourceRevision ingest(
            Long userId,
            CreativeRequests.SourceIngest request,
            String contextManifestJson,
            RuntimeOperationSubmissionClaim submissionClaim);

    CreativeViews.SourceChunkPage read(
            Long userId, CreativeRequests.SourceChunkRead request, String contextManifestJson);
}
