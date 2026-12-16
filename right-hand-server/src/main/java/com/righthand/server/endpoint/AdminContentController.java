package com.righthand.server.endpoint;

import com.righthand.admin.service.AdminBannerService;
import com.righthand.admin.service.AdminFaqService;
import com.righthand.admin.service.AdminOnboardingService;
import com.righthand.admin.service.AdminPromptService;
import com.righthand.admin.service.AdminSeoService;
import com.righthand.server.api.ApiPaths;
import com.righthand.server.api.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/admin")
public class AdminContentController {
    private final AdminBannerService bannerService;
    private final AdminFaqService faqService;
    private final AdminPromptService promptService;
    private final AdminOnboardingService onboardingService;
    private final AdminSeoService seoService;

    public AdminContentController(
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
    @PreAuthorize("hasAuthority('admin:manage')")
    public PageResponse<BannerResponse> listBanners(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(bannerService.list(page, size), AdminContentController::toBanner);
    }

    @PostMapping("/banners")
    @PreAuthorize("hasAuthority('admin:manage')")
    public ResponseEntity<BannerResponse> createBanner(@Valid @RequestBody BannerRequest request) {
        AdminBannerService.BannerView created = bannerService.create(request.toCommand());
        return ResponseEntity.created(location(created.id())).body(toBanner(created));
    }

    @PutMapping("/banners/{bannerId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    public BannerResponse updateBanner(@PathVariable long bannerId, @Valid @RequestBody BannerRequest request) {
        return toBanner(bannerService.update(bannerId, request.toCommand()));
    }

    @DeleteMapping("/banners/{bannerId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBanner(@PathVariable long bannerId) {
        bannerService.delete(bannerId);
    }

    @GetMapping("/faqs")
    @PreAuthorize("hasAuthority('admin:manage')")
    public PageResponse<FaqResponse> listFaqs(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(faqService.list(page, size), AdminContentController::toFaq);
    }

    @PostMapping("/faqs")
    @PreAuthorize("hasAuthority('admin:manage')")
    public ResponseEntity<FaqResponse> createFaq(@Valid @RequestBody FaqRequest request) {
        AdminFaqService.FaqView created = faqService.create(request.toCommand());
        return ResponseEntity.created(location(created.id())).body(toFaq(created));
    }

    @PutMapping("/faqs/{faqId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    public FaqResponse updateFaq(@PathVariable long faqId, @Valid @RequestBody FaqRequest request) {
        return toFaq(faqService.update(faqId, request.toCommand()));
    }

    @DeleteMapping("/faqs/{faqId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFaq(@PathVariable long faqId) {
        faqService.delete(faqId);
    }

    @GetMapping("/prompts")
    @PreAuthorize("hasAuthority('admin:manage')")
    public PageResponse<PromptResponse> listPrompts(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(promptService.list(page, size), AdminContentController::toPrompt);
    }

    @PostMapping("/prompts")
    @PreAuthorize("hasAuthority('admin:manage')")
    public ResponseEntity<PromptResponse> createPrompt(@Valid @RequestBody PromptRequest request) {
        AdminPromptService.PromptView created = promptService.create(request.toCommand());
        return ResponseEntity.created(location(created.id())).body(toPrompt(created));
    }

    @PutMapping("/prompts/{promptId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    public PromptResponse updatePrompt(@PathVariable long promptId, @Valid @RequestBody PromptRequest request) {
        return toPrompt(promptService.update(promptId, request.toCommand()));
    }

    @DeleteMapping("/prompts/{promptId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePrompt(@PathVariable long promptId) {
        promptService.delete(promptId);
    }

    @GetMapping("/onboarding-tours")
    @PreAuthorize("hasAuthority('admin:manage')")
    public PageResponse<TourResponse> listTours(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(onboardingService.list(page, size), AdminContentController::toTour);
    }

    @PostMapping("/onboarding-tours")
    @PreAuthorize("hasAuthority('admin:manage')")
    public ResponseEntity<TourResponse> createTour(@Valid @RequestBody TourRequest request) {
        AdminOnboardingService.TourView created = onboardingService.create(request.toCommand());
        return ResponseEntity.created(location(created.id())).body(toTour(created));
    }

    @PutMapping("/onboarding-tours/{tourId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    public TourResponse updateTour(@PathVariable long tourId, @Valid @RequestBody TourRequest request) {
        return toTour(onboardingService.update(tourId, request.toCommand()));
    }

    @DeleteMapping("/onboarding-tours/{tourId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTour(@PathVariable long tourId) {
        onboardingService.delete(tourId);
    }

    @GetMapping("/seo-pages")
    @PreAuthorize("hasAuthority('admin:manage')")
    public PageResponse<SeoResponse> listSeoPages(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(seoService.list(page, size), AdminContentController::toSeo);
    }

    @PostMapping("/seo-pages")
    @PreAuthorize("hasAuthority('admin:manage')")
    public ResponseEntity<SeoResponse> createSeoPage(@Valid @RequestBody SeoRequest request) {
        AdminSeoService.SeoPageView created = seoService.create(request.toCommand());
        return ResponseEntity.created(location(created.id())).body(toSeo(created));
    }

    @PutMapping("/seo-pages/{seoPageId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    public SeoResponse updateSeoPage(@PathVariable long seoPageId, @Valid @RequestBody SeoRequest request) {
        return toSeo(seoService.update(seoPageId, request.toCommand()));
    }

    @DeleteMapping("/seo-pages/{seoPageId}")
    @PreAuthorize("hasAuthority('admin:manage')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSeoPage(@PathVariable long seoPageId) {
        seoService.delete(seoPageId);
    }

    private static URI location(long id) {
        return ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
    }

    private static BannerResponse toBanner(AdminBannerService.BannerView view) {
        return new BannerResponse(view.id(), view.title(), view.imageUrl(), view.linkUrl(), view.sortOrder(),
                view.enabled(), view.startsAt(), view.endsAt(), view.createdAt(), view.updatedAt());
    }

    private static FaqResponse toFaq(AdminFaqService.FaqView view) {
        return new FaqResponse(view.id(), view.question(), view.answer(), view.category(), view.sortOrder(),
                view.enabled(), view.createdAt(), view.updatedAt());
    }

    private static PromptResponse toPrompt(AdminPromptService.PromptView view) {
        return new PromptResponse(view.id(), view.title(), view.content(), view.category(), view.tags(),
                view.enabled(), view.createdAt(), view.updatedAt());
    }

    private static TourResponse toTour(AdminOnboardingService.TourView view) {
        return new TourResponse(view.id(), view.code(), view.title(), view.description(), view.stepsJson(),
                view.enabled(), view.sortOrder(), view.createdAt(), view.updatedAt());
    }

    private static SeoResponse toSeo(AdminSeoService.SeoPageView view) {
        return new SeoResponse(view.id(), view.path(), view.title(), view.description(), view.keywords(),
                view.robots(), view.enabled(), view.createdAt(), view.updatedAt());
    }

    public record BannerRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 1024) String imageUrl,
            @Size(max = 1024) String linkUrl,
            int sortOrder,
            boolean enabled,
            Instant startsAt,
            Instant endsAt) {
        AdminBannerService.BannerCommand toCommand() {
            return new AdminBannerService.BannerCommand(title, imageUrl, linkUrl, sortOrder, enabled, startsAt, endsAt);
        }
    }

    public record FaqRequest(
            @NotBlank @Size(max = 500) String question,
            @NotBlank String answer,
            @Size(max = 64) String category,
            int sortOrder,
            boolean enabled) {
        AdminFaqService.FaqCommand toCommand() {
            return new AdminFaqService.FaqCommand(question, answer, category, sortOrder, enabled);
        }
    }

    public record PromptRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank String content,
            @Size(max = 64) String category,
            @Size(max = 500) String tags,
            boolean enabled) {
        AdminPromptService.PromptCommand toCommand() {
            return new AdminPromptService.PromptCommand(title, content, category, tags, enabled);
        }
    }

    public record TourRequest(
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 200) String title,
            @Size(max = 500) String description,
            @NotBlank @Size(max = 100000) String stepsJson,
            boolean enabled,
            int sortOrder) {
        AdminOnboardingService.TourCommand toCommand() {
            return new AdminOnboardingService.TourCommand(code, title, description, stepsJson, enabled, sortOrder);
        }
    }

    public record SeoRequest(
            @NotBlank @Size(max = 512) String path,
            @NotBlank @Size(max = 300) String title,
            @Size(max = 1000) String description,
            @Size(max = 500) String keywords,
            @Size(max = 100) String robots,
            boolean enabled) {
        AdminSeoService.SeoCommand toCommand() {
            return new AdminSeoService.SeoCommand(path, title, description, keywords, robots, enabled);
        }
    }

    public record BannerResponse(
            Long id, String title, String imageUrl, String linkUrl, int sortOrder, boolean enabled,
            Instant startsAt, Instant endsAt, Instant createdAt, Instant updatedAt) {
    }

    public record FaqResponse(
            Long id, String question, String answer, String category, int sortOrder, boolean enabled,
            Instant createdAt, Instant updatedAt) {
    }

    public record PromptResponse(
            Long id, String title, String content, String category, String tags, boolean enabled,
            Instant createdAt, Instant updatedAt) {
    }

    public record TourResponse(
            Long id, String code, String title, String description, String stepsJson, boolean enabled,
            int sortOrder, Instant createdAt, Instant updatedAt) {
    }

    public record SeoResponse(
            Long id, String path, String title, String description, String keywords, String robots,
            boolean enabled, Instant createdAt, Instant updatedAt) {
    }
}
