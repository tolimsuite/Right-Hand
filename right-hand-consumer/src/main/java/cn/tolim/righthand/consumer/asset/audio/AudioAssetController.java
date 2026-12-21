package cn.tolim.righthand.consumer.asset.audio;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.asset.audio.dto.AudioAssetDeleteRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.AudioAssetDetailRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.AudioAssetListRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.AudioAssetRenameRequest;
import cn.tolim.righthand.application.core.asset.audio.service.IAudioAssetBusinessService;
import cn.tolim.righthand.application.core.asset.audio.service.impl.PersonalVoiceAssetService;
import cn.tolim.righthand.application.core.asset.audio.vo.AudioAssetVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/audio-asset")
public class AudioAssetController extends BaseController {

    @Resource
    private IAudioAssetBusinessService audioAssetBusinessService;

    @Resource
    private PersonalVoiceAssetService personalVoiceAssets;

    @PostMapping("/personal/upload")
    public AjaxResult uploadPersonal(
            @RequestParam("file") MultipartFile file,
            @RequestParam("name") String name,
            @RequestParam(value = "avatar", required = false) MultipartFile avatar) {
        Long userId = SecurityUtils.getUserId();
        Long id = personalVoiceAssets.upload(file, name, avatar, userId);
        return success(audioAssetBusinessService.getDetailForClient(id, userId));
    }

    @PostMapping("/personal/update")
    public AjaxResult updatePersonal(
            @RequestParam("id") Long id,
            @RequestParam("name") String name,
            @RequestParam(value = "avatar", required = false) MultipartFile avatar,
            @RequestParam(value = "resetAvatar", defaultValue = "false") boolean resetAvatar) {
        Long userId = SecurityUtils.getUserId();
        personalVoiceAssets.update(id, name, avatar, resetAvatar, userId);
        return success(audioAssetBusinessService.getDetailForClient(id, userId));
    }

    @PostMapping("/list")
    public AjaxResult list(@RequestBody AudioAssetListRequest request) {
        Long userId = SecurityUtils.getUserId();
        IPage<AudioAssetVO> page = audioAssetBusinessService.listForClient(request, userId);
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", page.getRecords());
        ajax.put("total", page.getTotal());
        ajax.put("pageNum", page.getCurrent());
        ajax.put("pageSize", page.getSize());
        return ajax;
    }

    @PostMapping("/detail")
    public AjaxResult getDetail(@Valid @RequestBody AudioAssetDetailRequest request) {
        Long userId = SecurityUtils.getUserId();
        AudioAssetVO vo = audioAssetBusinessService.getDetailForClient(request.getId(), userId);
        return success(vo);
    }

    @PostMapping("/rename")
    public AjaxResult rename(@Valid @RequestBody AudioAssetRenameRequest request) {
        Long userId = SecurityUtils.getUserId();
        audioAssetBusinessService.renameForClient(request, userId);
        return success();
    }

    @PostMapping("/delete")
    public AjaxResult delete(@Valid @RequestBody AudioAssetDeleteRequest request) {
        Long userId = SecurityUtils.getUserId();
        audioAssetBusinessService.deleteForClient(request, userId);
        return success();
    }
}
