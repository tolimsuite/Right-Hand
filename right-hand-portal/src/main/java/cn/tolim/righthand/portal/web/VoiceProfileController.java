package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.media.VoiceProfile;
import cn.tolim.righthand.domain.media.VoiceProfileStatus;
import cn.tolim.righthand.plugin.profile.VoiceProfileService;
import cn.tolim.righthand.request.dto.VoiceProfileCreateRequest;
import cn.tolim.righthand.request.dto.VoiceProfilePageView;
import cn.tolim.righthand.request.dto.VoiceProfileView;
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
import java.util.function.Function;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
@RequestMapping(ApiRoutes.VOICE_PROFILES)
public class VoiceProfileController {

    private static final String DEFAULT_PAGE = "0";
    private static final String DEFAULT_SIZE = "20";

    private final VoiceProfileService voiceProfileService;

    public VoiceProfileController(VoiceProfileService voiceProfileService) {
        this.voiceProfileService = Validate.notNull(voiceProfileService, "voiceProfileService");
    }

    @Operation(summary = "创建音色档案")
    @PostMapping
    public ResponseEntity<VoiceProfileView> create(@Valid @RequestBody VoiceProfileCreateRequest request) {
        VoiceProfile profile = voiceProfileService.create(request.name(), request.provider(), request.model(),
                request.voiceId(), optionalId(request.sampleAssetId()),
                request.status() == null ? null : VoiceProfileStatus.fromWire(request.status()));
        URI location = URI.create(ApiRoutes.VOICE_PROFILES + "/" + profile.voiceProfileId().value());
        return ResponseEntity.created(location).body(VoiceProfileView.of(profile));
    }

    @Operation(summary = "分页查询音色档案")
    @GetMapping
    public VoiceProfilePageView list(@RequestParam(name = "page", defaultValue = DEFAULT_PAGE) String page,
                                     @RequestParam(name = "size", defaultValue = DEFAULT_SIZE) String size) {
        PageRequest request = PageRequest.of(parseNumber(page, "page", Integer::parseInt),
                parseNumber(size, "size", Integer::parseInt));
        PageResponse<VoiceProfile> found = voiceProfileService.list(request);
        return new VoiceProfilePageView(found.items().stream().map(VoiceProfileView::of).toList(),
                found.total(), found.page(), found.size(), found.hasNext());
    }

    @Operation(summary = "查询音色档案详情")
    @GetMapping("/{voiceProfileId}")
    public VoiceProfileView find(@PathVariable("voiceProfileId") String voiceProfileId) {
        return VoiceProfileView.of(voiceProfileService.find(Id.of(voiceProfileId)));
    }

    @Operation(summary = "删除音色档案")
    @DeleteMapping("/{voiceProfileId}")
    public ResponseEntity<Void> delete(@PathVariable("voiceProfileId") String voiceProfileId) {
        voiceProfileService.delete(Id.of(voiceProfileId));
        return ResponseEntity.noContent().build();
    }

    private static Id optionalId(String raw) {
        return raw == null ? null : Id.of(raw);
    }

    private static <T> T parseNumber(String raw, String field, Function<String, T> parser) {
        try {
            return parser.apply(raw);
        } catch (NumberFormatException exception) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, exception, field);
        }
    }
}
