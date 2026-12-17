package com.righthand.apps.endpoint.assistant.skill;

import com.righthand.support.ApiPaths;
import com.righthand.apps.api.PageResponse;
import com.righthand.skill.service.skill.SkillService;
import com.righthand.skill.service.skill.SkillView;
import java.util.function.Function;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.API_PATH + "/assistant")
public class AssistantSkillDirectoryController {
    private final SkillService skillService;

    public AssistantSkillDirectoryController(SkillService skillService) {
        this.skillService = skillService;
    }

    @GetMapping("/skills")
    @PreAuthorize("hasAuthority('assistant:read')")
    public PageResponse<SkillView> page(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(skillService.listSkills(page, size), Function.identity());
    }
}
