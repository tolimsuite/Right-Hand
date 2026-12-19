package cn.tolim.righthand.application.core.assistant.source.service;

import cn.tolim.righthand.application.core.assistant.source.dto.SourceImportRequests;
import cn.tolim.righthand.application.core.assistant.source.vo.SourceImportViews;

public interface AssistantSourceImportService {
    SourceImportViews.Command upload(Long userId, SourceImportRequests.Upload request);

    SourceImportViews.Page page(Long userId, SourceImportRequests.Page request);

    SourceImportViews.Lookup lookup(Long userId, SourceImportRequests.Lookup request);

    cn.tolim.righthand.application.core.assistant.creative.vo.CreativeViews.SourceChunkPage content(
            Long userId, SourceImportRequests.Content request);

    SourceImportViews.Detail detail(Long userId, SourceImportRequests.Detail request);

    SourceImportViews.Command advance(Long userId, SourceImportRequests.Advance request);

    SourceImportViews.Command cancel(Long userId, SourceImportRequests.Cancel request);

    void recoverExpiredImports();
}
