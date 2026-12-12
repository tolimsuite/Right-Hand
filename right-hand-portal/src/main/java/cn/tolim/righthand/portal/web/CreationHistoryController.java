package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.request.dto.CreationHistoryEntryView;
import cn.tolim.righthand.request.dto.CreationHistoryView;
import cn.tolim.righthand.task.history.CreationHistoryEntry;
import cn.tolim.righthand.task.history.CreationHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.function.Function;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.CANVASES)
public class CreationHistoryController {

    private static final String DEFAULT_LIMIT = "50";
    private static final String LIMIT_PARAM = "limit";

    private final CreationHistoryService creationHistoryService;

    public CreationHistoryController(CreationHistoryService creationHistoryService) {
        this.creationHistoryService = creationHistoryService;
    }

    @Operation(summary = "查询创作历史时间线")
    @GetMapping("/{canvasId}/creation-history")
    public CreationHistoryView creationHistory(@PathVariable("canvasId") String canvasId,
                                               @RequestParam(name = LIMIT_PARAM, defaultValue = DEFAULT_LIMIT)
                                               String limit) {
        List<CreationHistoryEntry> entries = creationHistoryService.timeline(Id.of(canvasId),
                parseNumber(limit, LIMIT_PARAM, Integer::parseInt));
        return new CreationHistoryView(entries.stream().map(CreationHistoryController::toView).toList());
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }

    private static CreationHistoryEntryView toView(CreationHistoryEntry entry) {
        return new CreationHistoryEntryView(entry.type().code(), entry.at().toString(), entry.refId(),
                entry.summary());
    }
}
