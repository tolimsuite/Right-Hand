package cn.tolim.righthand.application.core.seo.contributor;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.mapper.RightHandComicProjectMapper;
import cn.tolim.righthand.application.core.project.service.IPublicProjectBusinessService;
import cn.tolim.righthand.application.core.project.vo.PublicProjectDetailVO;
import cn.tolim.righthand.application.core.seo.model.SeoModels.ContentCandidate;
import cn.tolim.righthand.application.core.seo.model.SeoModels.PublicDocument;
import cn.tolim.righthand.application.core.seo.service.PublicPageResolver;
import cn.tolim.righthand.application.core.seo.service.SeoPageContributor;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.Date;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PublishedProjectSeoPageContributor implements SeoPageContributor, PublicPageResolver {
    private static final String SOURCE_TYPE = "PUBLISHED_PROJECT";
    private final RightHandComicProjectMapper projectMapper;
    private final IPublicProjectBusinessService publicProjectService;
    private final MediaUrlResolver mediaUrlResolver;

    @Override
    public PublicDocument resolvePublicPage(String path) {
        if (!path.matches("/case/[1-9][0-9]{0,17}")) return null;
        PublicProjectDetailVO detail;
        try {
            detail = publicProjectService.getPublicProjectDetail(Long.valueOf(path.substring(6)));
        } catch (ServiceException ex) {
            return null;
        }
        PublicDocument page = new PublicDocument();
        page.setTitle(detail.getProjectName());
        page.setDescription(detail.getProjectDesc());
        page.setKeywords(String.join(
                ",",
                nonBlank(detail.getProjectName()),
                nonBlank(detail.getVideoStyleType()),
                typeName(detail.getProjectType()),
                "AI视频作品"));
        page.setImageUrl(mediaUrlResolver.toFullUrl(detail.getCoverUrl()));
        page.setVideoUrl(mediaUrlResolver.toFullUrl(detail.getFinalVideoUrl()));
        page.setInteractivePath("/case/?id=" + detail.getId());
        return page;
    }

    @Override
    public String sourceType() {
        return SOURCE_TYPE;
    }

    @Override
    public List<ContentCandidate> listIndexablePages() {
        List<RightHandComicProject> projects = projectMapper.selectList(new LambdaQueryWrapper<RightHandComicProject>()
                .select(
                        RightHandComicProject::getId, RightHandComicProject::getProjectName,
                        RightHandComicProject::getProjectDesc, RightHandComicProject::getProjectType,
                        RightHandComicProject::getVideoStyleType, RightHandComicProject::getCoverUrl,
                        RightHandComicProject::getPublishTime, RightHandComicProject::getUpdateTime)
                .eq(RightHandComicProject::getDelFlag, "0")
                .eq(RightHandComicProject::getIsPublic, "1")
                .in(RightHandComicProject::getStatus, 3, 4)
                .orderByDesc(RightHandComicProject::getPublishTime)
                .orderByDesc(RightHandComicProject::getId));
        return projects.stream().map(this::toCandidate).toList();
    }

    private ContentCandidate toCandidate(RightHandComicProject project) {
        ContentCandidate candidate = new ContentCandidate();
        candidate.setSourceId(String.valueOf(project.getId()));
        candidate.setPagePath("/case/" + project.getId());
        candidate.setPageTitle(project.getProjectName());
        candidate.setMetaDescription(project.getProjectDesc());
        candidate.setMetaKeywords(String.join(
                ",",
                nonBlank(project.getProjectName()),
                nonBlank(project.getVideoStyleType()),
                typeName(project.getProjectType()),
                "AI视频作品"));
        candidate.setOgImageUrl(project.getCoverUrl());
        candidate.setIndexable(true);
        candidate.setSitemapEnabled(true);
        candidate.setSourceUpdateTime(latest(project.getPublishTime(), project.getUpdateTime()));
        return candidate;
    }

    private Date latest(Date left, Date right) {
        if (left == null) return right;
        if (right == null) return left;
        return left.after(right) ? left : right;
    }

    private String typeName(String type) {
        if ("series".equalsIgnoreCase(type)) return "AI剧集";
        if ("movie".equalsIgnoreCase(type)) return "AI电影";
        return "AI视频";
    }

    private String nonBlank(String value) {
        return value == null ? "" : value.trim();
    }
}
