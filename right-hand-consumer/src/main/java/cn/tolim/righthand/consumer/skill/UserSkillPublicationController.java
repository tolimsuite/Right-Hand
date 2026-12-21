package cn.tolim.righthand.consumer.skill;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.skill.dto.SkillAdminRequests;
import cn.tolim.righthand.application.core.skill.service.ISkillAdminService;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping(API_PATH + "/user/runtime/creator/skill")
public class UserSkillPublicationController {
    private final ISkillAdminService skillAdminService;

    @PostMapping("/identity/edit")
    public AjaxResult editIdentity(@Valid @RequestBody SkillAdminRequests.IdentitySaveRequest request) {
        skillAdminService.updateOwnedIdentity(request, SecurityUtils.getUserId(), SecurityUtils.getUsername());
        return AjaxResult.success();
    }

    @PostMapping("/cover/upload")
    public AjaxResult uploadCover(@RequestParam("skillId") Long skillId, @RequestParam("file") MultipartFile file) {
        return AjaxResult.success(skillAdminService.uploadCover(
                skillId, file, SecurityUtils.getUserId(), SecurityUtils.getUsername(), false));
    }

    @PostMapping("/publication/settings")
    public AjaxResult publicationSettings(@RequestBody(required = false) SkillAdminRequests.EmptyRequest request) {
        return AjaxResult.success(skillAdminService.publicationSettings());
    }
}
