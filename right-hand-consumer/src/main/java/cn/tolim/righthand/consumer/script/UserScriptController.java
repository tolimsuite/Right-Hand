package cn.tolim.righthand.consumer.script;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicScript;
import cn.tolim.righthand.application.core.script.dto.ScriptSplitPreviewRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptAutoSaveRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptDeleteRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptDetailByProjectRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptQueryRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptSaveRequest;
import cn.tolim.righthand.application.core.script.dto.UserScriptUploadRequest;
import cn.tolim.righthand.application.core.script.helper.UserScriptContentHash;
import cn.tolim.righthand.application.core.script.service.IScriptSplitService;
import cn.tolim.righthand.application.core.script.service.IUserScriptBusinessService;
import cn.tolim.righthand.application.core.script.vo.ScriptSplitConfirmVO;
import cn.tolim.righthand.application.core.script.vo.ScriptSplitPreviewVO;
import cn.tolim.righthand.application.core.script.vo.UserScriptVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import com.github.pagehelper.PageInfo;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/script")
public class UserScriptController extends BaseController {
    @Resource
    private IUserScriptBusinessService userScriptBusinessService;

    @Resource
    private IScriptSplitService scriptSplitService;

    @PostMapping("/list")
    public AjaxResult list(@Valid @RequestBody UserScriptQueryRequest request) {
        Long userId = SecurityUtils.getUserId();
        List<RightHandComicScript> list = userScriptBusinessService.selectUserScriptList(request, userId);
        AjaxResult result = AjaxResult.success();
        result.put("total", new PageInfo<>(list).getTotal());
        result.put("data", list.stream().map(this::convertToVO).toList());
        return result;
    }

    @PostMapping("/detailByProject")
    public AjaxResult getInfoByProject(@Valid @RequestBody UserScriptDetailByProjectRequest request) {
        Long userId = SecurityUtils.getUserId();
        RightHandComicScript script = userScriptBusinessService.selectUserScriptByProject(
                request.getProjectId(), request.getEpisodeId(), userId);
        if (script == null) {
            return error(Messages.get("message.consumer.script.user_script_controller.1"));
        }
        return success(convertToVO(script));
    }

    @PostMapping("/save")
    public AjaxResult save(@Valid @RequestBody UserScriptSaveRequest request) {
        Long userId = SecurityUtils.getUserId();
        RightHandComicScript script = userScriptBusinessService.saveUserScript(request, userId);
        return success(convertToVO(script));
    }

    @PostMapping("/autoSave")
    public AjaxResult autoSave(@Valid @RequestBody UserScriptAutoSaveRequest request) {
        Long userId = SecurityUtils.getUserId();
        RightHandComicScript script = userScriptBusinessService.autoSaveUserScript(request, userId);
        return success(convertToVO(script));
    }

    @PostMapping("/upload")
    public AjaxResult upload(@Valid UserScriptUploadRequest request) {
        Long userId = SecurityUtils.getUserId();
        RightHandComicScript script = userScriptBusinessService.uploadUserScript(request, userId);
        return success(convertToVO(script));
    }

    @PostMapping("/split/preview")
    public AjaxResult splitPreview(@Valid @RequestBody ScriptSplitPreviewRequest request) {
        Long userId = SecurityUtils.getUserId();
        ScriptSplitPreviewVO result = scriptSplitService.previewSplit(request, userId);
        return success(result);
    }

    @PostMapping("/split/confirm")
    public AjaxResult splitConfirm(@Valid @RequestBody ScriptSplitPreviewRequest request) {
        Long userId = SecurityUtils.getUserId();
        ScriptSplitConfirmVO result = scriptSplitService.confirmSplit(request, userId);
        return success(result);
    }

    @PostMapping("/delete")
    public AjaxResult remove(@Valid @RequestBody UserScriptDeleteRequest request) {
        Long userId = SecurityUtils.getUserId();
        int result = userScriptBusinessService.softDeleteUserScriptById(request.getId(), userId);
        return toAjax(result);
    }

    private UserScriptVO convertToVO(RightHandComicScript script) {
        return UserScriptVO.builder()
                .id(script.getId())
                .projectId(script.getProjectId())
                .episodeId(script.getEpisodeId())
                .originalText(script.getOriginalText())
                .contentHash(UserScriptContentHash.calculate(script.getOriginalText()))
                .isExtracted(script.getIsExtracted())
                .comicVersion(script.getComicVersion())
                .status(script.getStatus())
                .createTime(script.getCreateTime())
                .updateTime(script.getUpdateTime())
                .build();
    }
}
