package cn.tolim.righthand.consumer.diagnostics;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.diagnostics.DiagnosticCrypto;
import cn.tolim.righthand.application.core.diagnostics.DiagnosticRepository;
import cn.tolim.righthand.application.core.diagnostics.DiagnosticSanitizer;
import cn.tolim.righthand.application.core.diagnostics.DiagnosticSettings;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import com.alibaba.fastjson2.JSONObject;
import io.swagger.v3.oas.annotations.Operation;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(API_PATH + "/user/diagnostics")
@RequiredArgsConstructor
public class DiagnosticClientController {
    private final DiagnosticSettings settings;
    private final DiagnosticRepository repository;
    private final DiagnosticSanitizer sanitizer;
    private final ConcurrentHashMap<Long, long[]> captureWindows = new ConcurrentHashMap<>();

    @PostMapping("/status")
    @Operation(
            summary = "Reads whether error collection is enabled for the current instance",
            description = "No business parameters. data.enabled is a boolean; no configuration secrets are returned.")
    public AjaxResult status() {
        SecurityUtils.getUserId();
        return AjaxResult.success(Map.of("enabled", settings.enabled()));
    }

    @PostMapping("/capture")
    @Operation(
            summary = "Append the actual error visible in the browser",
            description =
                    "The request includes a UUID eventId, a UUID requestId, an ISO8601 requestTime, and a diagnostic object. Only appends evidence from the current user's browser; does not overwrite the original server text.")
    public AjaxResult capture(@RequestBody JSONObject body) {
        Long userId = SecurityUtils.getUserId();
        if (!settings.enabled()) return AjaxResult.success(Map.of("accepted", false));
        String eventId, requestId, time;
        try {
            eventId = UUID.fromString(body.getString("eventId")).toString();
            requestId = UUID.fromString(body.getString("requestId")).toString();
            time = Instant.parse(body.getString("requestTime")).toString();
        } catch (Exception invalid) {
            throw new ServiceException(Messages.get("error.consumer.diagnostics.diagnostic_client_controller.1"));
        }
        if (body.getJSONObject("diagnostic") == null)
            throw new ServiceException(Messages.get("error.consumer.diagnostics.diagnostic_client_controller.2"));
        if (body.toJSONString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                > DiagnosticCrypto.MAX_PLAIN_BYTES)
            throw new ServiceException(Messages.get("error.consumer.diagnostics.diagnostic_client_controller.3"));
        long now = System.currentTimeMillis();
        if (captureWindows.size() > 10000)
            captureWindows.entrySet().removeIf(entry -> now - entry.getValue()[0] > 60000);
        long[] window = captureWindows.computeIfAbsent(userId, key -> new long[] {now, 0});
        synchronized (window) {
            if (now - window[0] > 60000) {
                window[0] = now;
                window[1] = 0;
            }
            if (window[1]++ >= 60) return AjaxResult.success(Map.of("accepted", false));
        }
        if (repository.storedBytes() >= 1024L * 1024 * 1024) return AjaxResult.success(Map.of("accepted", false));
        repository.browser(eventId, requestId, time, sanitizer.clean(body.getJSONObject("diagnostic")));
        return AjaxResult.success(Map.of("accepted", true));
    }
}
