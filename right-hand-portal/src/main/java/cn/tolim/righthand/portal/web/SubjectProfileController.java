package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.media.SubjectProfile;
import cn.tolim.righthand.plugin.profile.SubjectProfileService;
import cn.tolim.righthand.request.dto.SubjectCreateRequest;
import cn.tolim.righthand.request.dto.SubjectPageView;
import cn.tolim.righthand.request.dto.SubjectView;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.function.Function;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.SUBJECTS)
public class SubjectProfileController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final SubjectProfileService subjectProfileService;

    public SubjectProfileController(SubjectProfileService subjectProfileService) {
        this.subjectProfileService = Validate.notNull(subjectProfileService, "subjectProfileService");
    }

    @Operation(summary = "创建主体档案")
    @PostMapping
    public ResponseEntity<SubjectView> create(@Valid @RequestBody SubjectCreateRequest request) {
        List<Id> assetIds = request.assetIds() == null
                ? List.of()
                : request.assetIds().stream().map(Id::of).toList();
        SubjectProfile profile = subjectProfileService.create(request.name(), request.description(), assetIds);
        URI location = URI.create(ApiRoutes.SUBJECTS + "/" + profile.subjectProfileId().value());
        return ResponseEntity.created(location).body(SubjectView.of(profile));
    }

    @Operation(summary = "分页查询主体档案")
    @GetMapping
    public SubjectPageView list(@RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageRequest request = PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                parseNumber(size, "size", Integer::parseInt));
        PageResponse<SubjectProfile> found = subjectProfileService.list(request);
        return new SubjectPageView(found.items().stream().map(SubjectView::of).toList(), found.total(),
                found.page(), found.size(), found.hasNext());
    }

    @Operation(summary = "查询主体档案详情")
    @GetMapping("/{subjectProfileId}")
    public SubjectView find(@PathVariable("subjectProfileId") String subjectProfileId) {
        return SubjectView.of(subjectProfileService.find(Id.of(subjectProfileId)));
    }

    @Operation(summary = "删除主体档案")
    @DeleteMapping("/{subjectProfileId}")
    public ResponseEntity<Void> delete(@PathVariable("subjectProfileId") String subjectProfileId) {
        subjectProfileService.delete(Id.of(subjectProfileId));
        return ResponseEntity.noContent().build();
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }
}
