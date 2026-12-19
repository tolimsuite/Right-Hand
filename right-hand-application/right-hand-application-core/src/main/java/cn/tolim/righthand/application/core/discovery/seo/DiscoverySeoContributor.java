package cn.tolim.righthand.application.core.discovery.seo;

import cn.tolim.righthand.application.core.discovery.service.IDiscoveryMediaBusinessService;
import cn.tolim.righthand.application.core.discovery.vo.DiscoveryPublicVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandDiscoveryMedia;
import cn.tolim.righthand.application.core.platform.service.IRightHandDiscoveryMediaService;
import cn.tolim.righthand.application.core.seo.model.SeoModels.ContentCandidate;
import cn.tolim.righthand.application.core.seo.model.SeoModels.PublicDocument;
import cn.tolim.righthand.application.core.seo.service.PublicPageResolver;
import cn.tolim.righthand.application.core.seo.service.SeoPageContributor;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DiscoverySeoContributor implements SeoPageContributor, PublicPageResolver {
    private final IRightHandDiscoveryMediaService mediaService;
    private final IDiscoveryMediaBusinessService discoveryService;
    private final MediaUrlResolver mediaUrlResolver;

    @Override
    public String sourceType() {
        return "DISCOVERY";
    }

    @Override
    public List<ContentCandidate> listIndexablePages() {
        return mediaService
                .list(new LambdaQueryWrapper<RightHandDiscoveryMedia>()
                        .select(
                                RightHandDiscoveryMedia::getId,
                                RightHandDiscoveryMedia::getName,
                                RightHandDiscoveryMedia::getDescription,
                                RightHandDiscoveryMedia::getCoverUrl,
                                RightHandDiscoveryMedia::getMediaType,
                                RightHandDiscoveryMedia::getPublishTime,
                                RightHandDiscoveryMedia::getUpdateTime)
                        .eq(RightHandDiscoveryMedia::getDelFlag, "0")
                        .eq(RightHandDiscoveryMedia::getStatus, "0")
                        .eq(RightHandDiscoveryMedia::getReviewStatus, "APPROVED")
                        .eq(RightHandDiscoveryMedia::getSourceType, "ADMIN"))
                .stream()
                .map(media -> {
                    ContentCandidate page = new ContentCandidate();
                    page.setSourceId(media.getId().toString());
                    page.setPagePath("/discovery/" + media.getId());
                    page.setPageTitle(media.getName());
                    page.setMetaDescription(media.getDescription());
                    page.setMetaKeywords(Objects.toString(media.getName(), "") + ",AI创作");
                    page.setOgImageUrl(media.getCoverUrl());
                    page.setIndexable(true);
                    page.setSitemapEnabled(true);
                    page.setSourceUpdateTime(
                            Objects.isNull(media.getUpdateTime()) ? media.getPublishTime() : media.getUpdateTime());
                    return page;
                })
                .toList();
    }

    @Override
    public PublicDocument resolvePublicPage(String path) {
        if (!path.matches("/discovery/[1-9][0-9]{0,17}")) return null;
        DiscoveryPublicVO detail;
        try {
            detail = discoveryService.getPublic(Long.valueOf(path.substring("/discovery/".length())));
        } catch (ServiceException ex) {
            return null;
        }
        PublicDocument page = new PublicDocument();
        page.setTitle(detail.getName());
        page.setDescription(detail.getDescription());
        page.setKeywords(Objects.toString(detail.getName(), "") + ",AI创作");
        page.setImageUrl(mediaUrlResolver.toFullUrl(detail.getCoverUrl()));
        if (Objects.equals(detail.getMediaType(), "video"))
            page.setVideoUrl(mediaUrlResolver.toFullUrl(detail.getMediaUrl()));
        page.setInteractivePath("/discovery/?id=" + detail.getId());
        return page;
    }
}
