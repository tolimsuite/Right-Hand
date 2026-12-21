package cn.tolim.righthand.consumer.episode;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.episode.dto.UserEpisodeCreateRequest;
import cn.tolim.righthand.application.core.episode.dto.UserEpisodeDeleteRequest;
import cn.tolim.righthand.application.core.episode.dto.UserEpisodeDetailRequest;
import cn.tolim.righthand.application.core.episode.dto.UserEpisodeQueryRequest;
import cn.tolim.righthand.application.core.episode.dto.UserEpisodeSubmitAuditRequest;
import cn.tolim.righthand.application.core.episode.dto.UserEpisodeUpdateRequest;
import cn.tolim.righthand.application.core.episode.service.IUserEpisodeBusinessService;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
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
@RequestMapping(API_PATH + "/user/episode")
public class UserEpisodeController extends BaseController {
    @Resource
    private IUserEpisodeBusinessService userEpisodeBusinessService;

    @PostMapping("/list")
    public AjaxResult list(@Valid @RequestBody UserEpisodeQueryRequest request) {
        Long userId = SecurityUtils.getUserId();
        List<RightHandComicEpisode> list = userEpisodeBusinessService.selectUserEpisodeList(request, userId);
        long total = new PageInfo<>(list).getTotal();
        AjaxResult result = AjaxResult.success();
        result.put("total", total);
        result.put("data", userEpisodeBusinessService.convertToVOList(list));
        return result;
    }

    @PostMapping("/detail")
    public AjaxResult getInfo(@Valid @RequestBody UserEpisodeDetailRequest request) {
        Long userId = SecurityUtils.getUserId();
        RightHandComicEpisode episode = userEpisodeBusinessService.selectUserEpisodeById(request.getId(), userId);
        if (episode == null) {
            return error(Messages.get("message.consumer.episode.user_episode_controller.2"));
        }
        return success(userEpisodeBusinessService.convertToVO(episode));
    }

    @PostMapping("/create")
    public AjaxResult add(@Valid @RequestBody UserEpisodeCreateRequest request) {
        Long userId = SecurityUtils.getUserId();
        RightHandComicEpisode episode = userEpisodeBusinessService.insertUserEpisode(request, userId);
        return success(userEpisodeBusinessService.convertToVO(episode));
    }

    @PostMapping("/update")
    public AjaxResult edit(@Valid @RequestBody UserEpisodeUpdateRequest request) {
        Long userId = SecurityUtils.getUserId();
        RightHandComicEpisode episode = userEpisodeBusinessService.updateUserEpisode(request, userId);
        return success(userEpisodeBusinessService.convertToVO(episode));
    }

    @PostMapping("/delete")
    public AjaxResult remove(@Valid @RequestBody UserEpisodeDeleteRequest request) {
        Long userId = SecurityUtils.getUserId();
        int result = userEpisodeBusinessService.softDeleteUserEpisodeById(request.getId(), userId);
        return toAjax(result);
    }

    @PostMapping("/submit-audit")
    public AjaxResult submitAudit(@Valid @RequestBody UserEpisodeSubmitAuditRequest request) {
        Long userId = SecurityUtils.getUserId();
        try {
            userEpisodeBusinessService.submitAudit(request.getId(), userId);
            return success(Messages.get("message.consumer.episode.user_episode_controller.1"));
        } catch (RuntimeException e) {
            return error(e.getMessage());
        }
    }
}
