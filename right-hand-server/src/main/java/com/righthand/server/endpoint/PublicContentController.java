package com.righthand.server.endpoint;

import com.righthand.admin.service.AdminBannerService;
import com.righthand.admin.service.AdminFaqService;
import com.righthand.admin.service.AdminOnboardingService;
import com.righthand.admin.service.AdminPromptService;
import com.righthand.admin.service.AdminSeoService;
import com.righthand.server.api.ApiPaths;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/content")
public class PublicContentController {
    private final AdminBannerService bannerService;
    private final AdminFaqService faqService;
    private final AdminPromptService promptService;
    private final AdminOnboardingService onboardingService;
    private final AdminSeoService seoService;

    public PublicContentController(
            AdminBannerService bannerService,
            AdminFaqService faqService,
            AdminPromptService promptService,
            AdminOnboardingService onboardingService,
            AdminSeoService seoService) {
        this.bannerService = bannerService;
        this.faqService = faqService;
        this.promptService = promptService;
        this.onboardingService = onboardingService;
        this.seoService = seoService;
    }

    @GetMapping("/banners")
    public List<AdminContentController.BannerResponse> banners() {
        return bannerService.listActive().stream()
                .map(view -> new AdminContentController.BannerResponse(
                        view.id(), view.title(), view.imageUrl(), view.linkUrl(), view.sortOrder(), view.enabled(),
                        view.startsAt(), view.endsAt(), view.createdAt(), view.updatedAt()))
                .toList();
    }

    @GetMapping("/faqs")
    public List<AdminContentController.FaqResponse> faqs() {
        return faqService.listEnabled().stream()
                .map(view -> new AdminContentController.FaqResponse(
                        view.id(), view.question(), view.answer(), view.category(), view.sortOrder(),
                        view.enabled(), view.createdAt(), view.updatedAt()))
                .toList();
    }

    @GetMapping("/prompts")
    public List<AdminContentController.PromptResponse> prompts() {
        return promptService.listEnabled().stream()
                .map(view -> new AdminContentController.PromptResponse(
                        view.id(), view.title(), view.content(), view.category(), view.tags(), view.enabled(),
                        view.createdAt(), view.updatedAt()))
                .toList();
    }

    @GetMapping("/onboarding-tours")
    public List<AdminContentController.TourResponse> tours() {
        return onboardingService.listEnabled().stream()
                .map(view -> new AdminContentController.TourResponse(
                        view.id(), view.code(), view.title(), view.description(), view.stepsJson(),
                        view.enabled(), view.sortOrder(), view.createdAt(), view.updatedAt()))
                .toList();
    }

    @GetMapping("/seo-pages/{path}")
    public AdminContentController.SeoResponse seoPage(@PathVariable String path) {
        AdminSeoService.SeoPageView view = seoService.getByPath(path);
        return new AdminContentController.SeoResponse(view.id(), view.path(), view.title(), view.description(),
                view.keywords(), view.robots(), view.enabled(), view.createdAt(), view.updatedAt());
    }
}
