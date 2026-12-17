package com.righthand.apps.endpoint.asset;

import com.righthand.asset.service.voice.VoiceLibraryService;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/voice-library")
public class VoiceLibraryController {
    private final VoiceLibraryService voiceLibraryService;
    private final IdentityService identityService;

    public VoiceLibraryController(VoiceLibraryService voiceLibraryService, IdentityService identityService) {
        this.voiceLibraryService = voiceLibraryService;
        this.identityService = identityService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('asset:voice:read')")
    public PageResponse<VoiceLibraryService.VoiceView> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String gender,
            @RequestParam(required = false) String tagType,
            @RequestParam(required = false) String tagCode) {
        return PageResponse.from(
                voiceLibraryService.list(
                        identityService.currentPrincipal(),
                        page,
                        size,
                        keyword,
                        language,
                        gender,
                        tagType,
                        tagCode),
                view -> view);
    }

    @GetMapping("/tags")
    @PreAuthorize("hasAuthority('asset:voice:read')")
    public VoiceLibraryService.VoiceTagBundleResponse tags() {
        return voiceLibraryService.tags();
    }
}
