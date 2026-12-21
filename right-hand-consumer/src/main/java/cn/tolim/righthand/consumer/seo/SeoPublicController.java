package cn.tolim.righthand.consumer.seo;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.seo.model.SeoModels;
import cn.tolim.righthand.application.core.seo.service.PublicPageService;
import cn.tolim.righthand.application.core.seo.service.SeoManagementService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import io.swagger.v3.oas.annotations.Operation;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Anonymous
@RestController
@RequestMapping(API_PATH + "/seo/public")
@RequiredArgsConstructor
public class SeoPublicController {
    private final SeoManagementService seoService;
    private final PublicPageService publicPageService;

    @Operation(
            summary = "Public detail documentation",
            description =
                    "The gateway forwards the raw path and generates HTML according to current publication permissions; returns 404 if the resource does not exist or is no longer public.")
    @GetMapping(value = "/page", produces = "text/html;charset=UTF-8")
    public ResponseEntity<String> page(
            @RequestHeader(value = "X-RightHand-Public-Path", required = false) String path) {
        String html = publicPageService.render(path);
        return ResponseEntity.status(html == null ? 404 : 200)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(
                        "Content-Security-Policy",
                        "default-src 'none'; style-src 'unsafe-inline'; img-src https: http:; media-src https: http:; base-uri 'none'; frame-ancestors 'self'")
                .header("X-Robots-Tag", html == null ? "noindex,nofollow" : "all")
                .contentType(new MediaType("text", "html", StandardCharsets.UTF_8))
                .body(
                        html == null
                                ? "<!doctype html><html lang=\"zh-CN\"><meta charset=\"utf-8\"><title>页面不存在</title><main><h1>页面不存在或已下线</h1><a href=\"/\">返回首页</a></main></html>"
                                : html);
    }

    @GetMapping(value = "/robots.txt", produces = "text/plain;charset=UTF-8")
    public ResponseEntity<String> robots() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(10)).cachePublic())
                .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
                .body(seoService.robots());
    }

    @GetMapping(value = "/sitemap.xml", produces = "application/xml;charset=UTF-8")
    public ResponseEntity<String> sitemap() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(10)).cachePublic())
                .contentType(new MediaType("application", "xml", StandardCharsets.UTF_8))
                .body(seoService.sitemap());
    }

    @GetMapping("/meta")
    public ResponseEntity<SeoModels.MetaView> meta(@RequestParam String path) {
        SeoModels.MetaView meta = seoService.meta(path);
        if (meta == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(meta);
    }
}
