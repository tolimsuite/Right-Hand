package cn.tolim.righthand.application.core.seo.service;

import cn.tolim.righthand.application.core.seo.model.SeoModels;

public interface PublicPageResolver {
    SeoModels.PublicDocument resolvePublicPage(String path);
}
