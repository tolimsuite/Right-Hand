package cn.tolim.righthand.consumer.voice;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.voice.dto.VoiceLibraryListRequest;
import cn.tolim.righthand.application.core.voice.service.IVoiceLibraryBusinessService;
import cn.tolim.righthand.application.core.voice.vo.VoiceLibraryVO;
import cn.tolim.righthand.application.core.voice.vo.VoiceTagBundleVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/user/voice-library")
public class VoiceLibraryController extends BaseController {
    @Resource
    private IVoiceLibraryBusinessService voiceLibraryBusinessService;

    @PostMapping("/list")
    public AjaxResult list(@RequestBody VoiceLibraryListRequest request) {
        IPage<VoiceLibraryVO> page = voiceLibraryBusinessService.listForClient(request);
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", page.getRecords());
        ajax.put("total", page.getTotal());
        ajax.put("pageNum", page.getCurrent());
        ajax.put("pageSize", page.getSize());
        return ajax;
    }

    @PostMapping("/tags")
    public AjaxResult tags() {
        VoiceTagBundleVO bundle = voiceLibraryBusinessService.buildTagBundle();
        return success(bundle);
    }
}
