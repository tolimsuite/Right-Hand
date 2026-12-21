package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.relay.OfficialRelayService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/official-relay/{id}")
@RequiredArgsConstructor
public class OfficialRelayController extends BaseController {
    private final OfficialRelayService relay;

    public record CredentialInput(@NotBlank String apiKey) {
        @Override
        public String toString() {
            return "CredentialInput[protected]";
        }
    }

    public record SelectionInput(
            @NotNull @Positive Long modelId,
            @NotNull @PositiveOrZero Long expectedVersion,
            @NotNull Boolean selected,
            boolean activate) {}

    public record DisplayItem(
            @NotNull @Positive Long modelId,
            @NotNull @PositiveOrZero Long expectedVersion,
            @NotNull Boolean displayed) {}

    public record DisplayInput(
            @NotNull @Size(min = 1, max = 2000) List<@NotNull @Valid DisplayItem> changes) {}

    public record ConnectionInput(
            @NotBlank @Size(max = 255) String expectedBaseUrl,
            @NotBlank @Size(max = 255) String baseUrl) {}

    @GetMapping("/catalog")
    @PreAuthorize(
            "@ss.hasPermi('right-hand:right-hand-provider:list') and @ss.hasPermi('right-hand:right-hand-model:list')")
    public AjaxResult catalog(@PathVariable long id) {
        return success(relay.catalog(id));
    }

    @PutMapping("/connection")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    @Log(title = "编辑 Relay 供应商", businessType = BusinessType.UPDATE)
    public AjaxResult connection(@PathVariable long id, @Valid @RequestBody ConnectionInput input) {
        relay.updateConnection(id, input.expectedBaseUrl(), input.baseUrl(), getUsername());
        return success();
    }

    @PutMapping("/credential")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    @Log(title = "连接右手 AI官方中转", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    public AjaxResult credential(@PathVariable long id, @Valid @RequestBody CredentialInput input) {
        relay.connect(id, input.apiKey(), getUsername());
        return success();
    }

    @PostMapping("/sync")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    @Log(title = "同步右手 AI中转目录", businessType = BusinessType.UPDATE)
    public AjaxResult sync(@PathVariable long id) {
        relay.sync(id, getUsername());
        return success();
    }

    @PutMapping("/selection")
    @PreAuthorize(
            "@ss.hasPermi('right-hand:right-hand-provider:edit') and (!#input.activate() or @ss.hasPermi('right-hand:right-hand-model:edit'))")
    @Log(title = "设置右手 AI型号中转", businessType = BusinessType.UPDATE)
    public AjaxResult selection(@PathVariable long id, @Valid @RequestBody SelectionInput input) {
        relay.changeSelection(
                id, input.modelId(), input.expectedVersion(), input.selected(), input.activate(), getUsername());
        return success();
    }

    @PutMapping("/display")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:edit')")
    @Log(title = "设置Relay目录展示", businessType = BusinessType.UPDATE)
    public AjaxResult display(@PathVariable long id, @Valid @RequestBody DisplayInput input) {
        relay.changeDisplay(
                id,
                input.changes().stream()
                        .map(item -> new OfficialRelayService.DisplayChange(
                                item.modelId(), item.expectedVersion(), item.displayed()))
                        .toList(),
                getUsername());
        return success();
    }

    @GetMapping("/usage")
    @PreAuthorize("@ss.hasPermi('right-hand:right-hand-provider:query')")
    public AjaxResult usage(@PathVariable long id) {
        return success(relay.usage(id));
    }
}
