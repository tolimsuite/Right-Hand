package cn.tolim.righthand.application.core.seo.service;

import cn.tolim.righthand.application.core.seo.model.SeoModels.ContentCandidate;
import java.util.List;

public interface SeoPageContributor {
    String sourceType();

    List<ContentCandidate> listIndexablePages();
}
