package cn.tolim.righthand.consumer.storyboard;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.storyboard.dto.DeleteGenRecordRequest;
import cn.tolim.righthand.application.core.storyboard.dto.GenRecordDetailRequest;
import cn.tolim.righthand.application.core.storyboard.dto.GenRecordListRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardGenRecordListRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardWorkbenchService;
import cn.tolim.righthand.application.core.storyboard.vo.GenRecordVO;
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
@RequestMapping(API_PATH + "/user/storyboard/record")
public class GenRecordController extends BaseController {

    @Resource
    private IStoryboardWorkbenchService storyboardWorkbenchService;

    @PostMapping("/list")
    public AjaxResult list(@Valid @RequestBody GenRecordListRequest request) {
        Long userId = SecurityUtils.getUserId();
        List<GenRecordVO> list = storyboardWorkbenchService.listGenRecords(request, userId);
        return success(list);
    }

    @PostMapping("/detail")
    public AjaxResult detail(@Valid @RequestBody GenRecordDetailRequest request) {
        Long userId = SecurityUtils.getUserId();
        GenRecordVO vo = storyboardWorkbenchService.getGenRecordDetail(request, userId);
        return success(vo);
    }

    @PostMapping("/list-by-storyboard")
    public AjaxResult listByStoryboard(@Valid @RequestBody StoryboardGenRecordListRequest request) {
        Long userId = SecurityUtils.getUserId();
        List<GenRecordVO> list = storyboardWorkbenchService.listGenRecordsByStoryboard(request, userId);
        return success(list);
    }

    @PostMapping("/delete")
    public AjaxResult delete(@Valid @RequestBody DeleteGenRecordRequest request) {
        Long userId = SecurityUtils.getUserId();
        storyboardWorkbenchService.deleteGenRecord(request, userId);
        return success(Messages.get("message.consumer.asset.controller.user_comic_asset_controller.3"));
    }
}
