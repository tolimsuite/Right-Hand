package cn.tolim.righthand.mgt.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.channel.ChannelInvocationRepository;
import cn.tolim.righthand.domain.channel.ChannelInvocationSummary;
import cn.tolim.righthand.domain.channel.ChannelInvocationUsage;
import cn.tolim.righthand.request.dto.ChannelHealthItemView;
import cn.tolim.righthand.request.dto.ChannelHealthView;
import cn.tolim.righthand.request.dto.ChannelUsageItemView;
import cn.tolim.righthand.request.dto.ChannelUsageView;
import cn.tolim.righthand.request.web.ApiRoutes;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;

@RestController
@RequestMapping(ApiRoutes.CHANNELS)
public class ChannelHealthController {

    static final int DEFAULT_WINDOW_HOURS = 24;
    static final int MAX_WINDOW_HOURS = 168;
    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final ChannelInvocationRepository invocations;
    private final Clock clock;

    @Autowired
    public ChannelHealthController(ChannelInvocationRepository invocations) {
        this(invocations, Clock.systemUTC());
    }

    ChannelHealthController(ChannelInvocationRepository invocations, Clock clock) {
        this.invocations = Validate.notNull(invocations, "invocations");
        this.clock = Validate.notNull(clock, "clock");
    }

    @Operation(summary = "查询渠道健康统计")
    @GetMapping("/health")
    public ChannelHealthView health(@RequestParam(name = "hours", defaultValue = "24") String hours,
                                    @RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                    @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        Window window = window(hours, page, size);
        List<ChannelInvocationSummary> rows = invocations.channelSummary(window.since());
        PageResponse<ChannelInvocationSummary> found = PageResponse.of(page(rows, window.page()), rows.size(),
                window.page());
        return new ChannelHealthView(window.hours(), window.since().toString(),
                found.items().stream().map(ChannelHealthController::healthItem).toList(),
                found.total(), found.page(), found.size(), found.hasNext());
    }

    @Operation(summary = "查询渠道用量统计")
    @GetMapping("/usage")
    public ChannelUsageView usage(@RequestParam(name = "hours", defaultValue = "24") String hours,
                                  @RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                  @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        Window window = window(hours, page, size);
        List<ChannelInvocationUsage> rows = invocations.capabilityUsage(window.since());
        PageResponse<ChannelInvocationUsage> found = PageResponse.of(page(rows, window.page()), rows.size(),
                window.page());
        return new ChannelUsageView(window.hours(), window.since().toString(),
                found.items().stream().map(ChannelHealthController::usageItem).toList(),
                found.total(), found.page(), found.size(), found.hasNext());
    }

    private Window window(String hours, String page, String size) {
        int windowHours = Math.min(parseNumber(hours, "hours", Integer::parseInt), MAX_WINDOW_HOURS);
        Validate.range(windowHours, "hours", 1, MAX_WINDOW_HOURS);
        PageRequest pageRequest = PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                parseNumber(size, "size", Integer::parseInt));
        return new Window(windowHours, clock.instant().minus(Duration.ofHours(windowHours)), pageRequest);
    }

    private static <T> List<T> page(List<T> rows, PageRequest request) {
        int from = (int) Math.min(request.offset(), rows.size());
        int to = Math.min(from + request.size(), rows.size());
        return rows.subList(from, to);
    }

    private static ChannelHealthItemView healthItem(ChannelInvocationSummary summary) {
        return new ChannelHealthItemView(summary.channelName(), summary.modelId(), summary.invocations(),
                summary.successes(), summary.failures(), summary.successRate(), summary.averageLatencyMs(),
                wire(summary.lastSuccessAt()), wire(summary.lastFailureAt()));
    }

    private static ChannelUsageItemView usageItem(ChannelInvocationUsage usage) {
        return new ChannelUsageItemView(usage.channelName(), usage.capability().code(), usage.invocations(),
                usage.successes(), usage.failures(), usage.averageLatencyMs());
    }

    private static String wire(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }

    private record Window(int hours, Instant since, PageRequest page) {
    }
}
