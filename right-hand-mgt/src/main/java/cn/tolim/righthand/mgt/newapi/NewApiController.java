package cn.tolim.righthand.mgt.newapi;

import cn.tolim.righthand.application.core.newapi.NewApiService;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/right-hand/newapi/{providerId}")
public class NewApiController extends BaseController {
    private final NewApiService service;

    @GetMapping("/account")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    public AjaxResult account(@PathVariable Long providerId) {
        return success(service.account(providerId));
    }

    @GetMapping("/tokens")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    public AjaxResult tokens(@PathVariable Long providerId, @RequestParam(defaultValue = "1") int page) {
        return success(service.tokens(providerId, page));
    }

    @PostMapping("/bind-token")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    public AjaxResult bind(@PathVariable Long providerId, @Valid @RequestBody BindToken request) {
        service.bindToken(providerId, request.tokenId(), request.group());
        return success();
    }

    @GetMapping("/catalog")
    @PreAuthorize(
            "@ss.hasPermi('right-hand:right-hand-provider:edit') and @ss.hasPermi('right-hand:right-hand-model:list')")
    public AjaxResult catalog(@PathVariable Long providerId, @RequestParam String group) {
        return success(service.catalog(providerId, group));
    }

    public record BindToken(
            @Positive long tokenId, @NotBlank String group) {}

    @PostMapping("/create-token")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    public AjaxResult create(@PathVariable Long providerId, @Valid @RequestBody CreateToken request) {
        service.createAndBindToken(providerId, request.group());
        return success();
    }

    public record CreateToken(@NotBlank String group) {}

    @PostMapping("/import")
    @PreAuthorize(
            "@ss.hasPermi('right-hand:right-hand-provider:edit') and @ss.hasPermi('right-hand:right-hand-model:add')")
    public AjaxResult importModels(@PathVariable Long providerId, @Valid @RequestBody ImportModels request) {
        return success(service.importModels(providerId, request.group(), request.selections(), getUsername()));
    }

    public record ImportModels(@NotBlank String group, java.util.List<NewApiService.Selection> selections) {}
}
