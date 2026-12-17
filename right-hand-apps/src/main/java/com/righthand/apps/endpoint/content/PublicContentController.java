package com.righthand.apps.endpoint.content;

import com.righthand.mgt.service.content.MgtBannerService;
import com.righthand.mgt.service.content.MgtFaqService;
import com.righthand.mgt.service.content.MgtOnboardingService;
import com.righthand.mgt.service.content.MgtPromptService;
import com.righthand.mgt.service.content.MgtSeoService;
import com.righthand.support.ApiPaths;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/content")
public class PublicContentController {
    private final MgtBannerService bannerService;
    private final MgtFaqService faqService;
    private final MgtPromptService promptService;
    private final MgtOnboardingService onboardingService;
    private final MgtSeoService seoService;

    public PublicContentController(
            MgtBannerService bannerService,
            MgtFaqService faqService,
            MgtPromptService promptService,
            MgtOnboardingService onboardingService,
            MgtSeoService seoService) {
        this.bannerService = bannerService;
        this.faqService = faqService;
        this.promptService = promptService;
        this.onboardingService = onboardingService;
        this.seoService = seoService;
    }

    @GetMapping("/banners")
    public List<MgtContentController.BannerResponse> banners() {
        return bannerService.listActive().stream()
                .map(view -> new MgtContentController.BannerResponse(
                        view.id(), view.title(), view.imageUrl(), view.linkUrl(), view.sortOrder(), view.enabled(),
                        view.startsAt(), view.endsAt(), view.createdAt(), view.updatedAt()))
                .toList();
    }

    @GetMapping("/faqs")
    public List<MgtContentController.FaqResponse> faqs() {
        return faqService.listEnabled().stream()
                .map(view -> new MgtContentController.FaqResponse(
                        view.id(), view.question(), view.answer(), view.category(), view.sortOrder(),
                        view.enabled(), view.createdAt(), view.updatedAt()))
                .toList();
    }

    @GetMapping("/prompts")
    public List<MgtContentController.PromptResponse> prompts() {
        return promptService.listEnabled().stream()
                .map(view -> new MgtContentController.PromptResponse(
                        view.id(), view.title(), view.content(), view.category(), view.tags(), view.enabled(),
                        view.createdAt(), view.updatedAt()))
                .toList();
    }

    @GetMapping("/onboarding-tours")
    public List<MgtContentController.TourResponse> tours() {
        return onboardingService.listEnabled().stream()
                .map(view -> new MgtContentController.TourResponse(
                        view.id(), view.code(), view.title(), view.description(), view.stepsJson(),
                        view.enabled(), view.sortOrder(), view.createdAt(), view.updatedAt()))
                .toList();
    }

    @GetMapping("/seo-pages/{path}")
    public MgtContentController.SeoResponse seoPage(@PathVariable String path) {
        MgtSeoService.SeoPageView view = seoService.getByPath(path);
        return new MgtContentController.SeoResponse(view.id(), view.path(), view.title(), view.description(),
                view.keywords(), view.robots(), view.enabled(), view.createdAt(), view.updatedAt());
    }
}
