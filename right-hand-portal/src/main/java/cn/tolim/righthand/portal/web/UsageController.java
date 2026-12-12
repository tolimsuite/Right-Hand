package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.ops.UsageService;
import cn.tolim.righthand.request.dto.DailyUsageView;
import cn.tolim.righthand.request.dto.UsageSummaryView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.USAGE)
public class UsageController {

    private final UsageService usageService;

    public UsageController(UsageService usageService) {
        this.usageService = usageService;
    }

    @Operation(summary = "查询用量汇总")
    @GetMapping("/summary")
    public UsageSummaryView summary(@RequestParam(name = "from", required = false) String from,
                                    @RequestParam(name = "to", required = false) String to) {
        return UsageSummaryView.of(usageService.summary(parseInstant(from, "from"), parseInstant(to, "to")));
    }

    @Operation(summary = "查询每日任务用量")
    @GetMapping("/tasks/daily")
    public DailyUsageView daily(@RequestParam(name = "from", required = false) String from,
                                @RequestParam(name = "to", required = false) String to) {
        return DailyUsageView.of(usageService.dailyTaskCounts(parseInstant(from, "from"), parseInstant(to, "to")));
    }

    private static Instant parseInstant(String raw, String field) {
        if (raw == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(raw).toInstant();
        } catch (DateTimeParseException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }
}
