package cn.tolim.righthand.consumer.asset.audio;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioDeleteRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioListRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioRenameRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.ReferenceAudioUploadRequest;
import cn.tolim.righthand.application.core.asset.audio.service.IReferenceAudioBusinessService;
import cn.tolim.righthand.application.core.asset.audio.vo.ReferenceAudioVO;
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
@RequestMapping(API_PATH + "/user/reference-audio")
public class ReferenceAudioController extends BaseController {

    @Resource
    private IReferenceAudioBusinessService referenceAudioBusinessService;

    @PostMapping("/upload")
    public AjaxResult upload(@Valid @RequestBody ReferenceAudioUploadRequest request) {
        Long userId = SecurityUtils.getUserId();
        ReferenceAudioVO vo = referenceAudioBusinessService.upload(request, userId);
        return success(vo);
    }

    @PostMapping("/upload-file")
    public AjaxResult uploadFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam("projectId") Long projectId,
            @RequestParam(value = "episodeId", required = false) Long episodeId) {
        return success(referenceAudioBusinessService.uploadFile(file, projectId, episodeId, SecurityUtils.getUserId()));
    }

    @PostMapping("/list")
    public AjaxResult list(@Valid @RequestBody ReferenceAudioListRequest request) {
        Long userId = SecurityUtils.getUserId();
        IPage<ReferenceAudioVO> page = referenceAudioBusinessService.list(request, userId);
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", page.getRecords());
        ajax.put("total", page.getTotal());
        ajax.put("pageNum", page.getCurrent());
        ajax.put("pageSize", page.getSize());
        return ajax;
    }

    @PostMapping("/rename")
    public AjaxResult rename(@Valid @RequestBody ReferenceAudioRenameRequest request) {
        Long userId = SecurityUtils.getUserId();
        referenceAudioBusinessService.rename(request, userId);
        return success();
    }

    @PostMapping("/delete")
    public AjaxResult delete(@Valid @RequestBody ReferenceAudioDeleteRequest request) {
        Long userId = SecurityUtils.getUserId();
        referenceAudioBusinessService.delete(request, userId);
        return success();
    }
}
