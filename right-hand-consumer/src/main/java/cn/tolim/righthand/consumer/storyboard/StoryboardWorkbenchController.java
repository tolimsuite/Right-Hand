package cn.tolim.righthand.consumer.storyboard;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.storyboard.dto.StoryboardCreateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardDeleteRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardDetailRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardListRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardSaveRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardSortRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardWorkbenchService;
import cn.tolim.righthand.application.core.storyboard.vo.StoryboardVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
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
@RequestMapping(API_PATH + "/user/storyboard")
public class StoryboardWorkbenchController extends BaseController {

    @Resource
    private IStoryboardWorkbenchService storyboardWorkbenchService;

    @PostMapping("/list")
    public AjaxResult list(@Valid @RequestBody StoryboardListRequest request) {
        Long userId = SecurityUtils.getUserId();
        List<StoryboardVO> list = storyboardWorkbenchService.listStoryboards(request, userId);
        return success(list);
    }

    @PostMapping("/detail")
    public AjaxResult detail(@Valid @RequestBody StoryboardDetailRequest request) {
        Long userId = SecurityUtils.getUserId();
        StoryboardVO vo = storyboardWorkbenchService.getStoryboardDetail(request, userId);
        return success(vo);
    }

    @PostMapping("/create")
    public AjaxResult create(@Valid @RequestBody StoryboardCreateRequest request) {
        Long userId = SecurityUtils.getUserId();
        StoryboardVO vo = storyboardWorkbenchService.createStoryboard(request, userId);
        return success(vo);
    }

    @PostMapping("/delete")
    public AjaxResult delete(@Valid @RequestBody StoryboardDeleteRequest request) {
        Long userId = SecurityUtils.getUserId();
        int deletedCount = storyboardWorkbenchService.deleteStoryboard(request, userId);
        return AjaxResult.success(
                Messages.get("message.consumer.asset.controller.user_comic_asset_controller.3"), deletedCount);
    }

    @PostMapping("/sort")
    public AjaxResult sort(@Valid @RequestBody StoryboardSortRequest request) {
        Long userId = SecurityUtils.getUserId();
        storyboardWorkbenchService.sortStoryboards(request, userId);
        return success(Messages.get("message.consumer.storyboard.storyboard_workbench_controller.1"));
    }

    @PostMapping("/update")
    public AjaxResult update(@Valid @RequestBody StoryboardSaveRequest request) {
        Long userId = SecurityUtils.getUserId();
        storyboardWorkbenchService.saveStoryboard(request, userId);
        return success(Messages.get("message.consumer.projectgenconfig.project_gen_config_controller.1"));
    }
}
