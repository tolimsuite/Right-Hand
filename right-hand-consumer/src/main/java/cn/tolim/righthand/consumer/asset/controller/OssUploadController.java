package cn.tolim.righthand.consumer.asset.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.dto.OssUploadResponse;
import cn.tolim.righthand.application.core.platform.service.IOssBusinessService;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/oss")
public class OssUploadController {
    @Resource
    private IOssBusinessService ossBusinessService;

    @PostMapping("/upload")
    public AjaxResult upload(
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(value = "customDir", required = false) String customDir) {
        try {
            List<OssUploadResponse> responses = ossBusinessService.uploadList(files, customDir);

            AjaxResult ajax =
                    AjaxResult.success(Messages.get("message.consumer.asset.controller.oss_upload_controller.1"));
            ajax.put("data", responses);
            ajax.put("count", responses.size());
            return ajax;
        } catch (RuntimeException e) {
            log.error(Messages.get("log.consumer.asset.controller.oss_upload_controller.1", e.getMessage()), e);
            return AjaxResult.error(e.getMessage());
        } catch (Exception e) {
            log.error(Messages.get("log.consumer.asset.controller.oss_upload_controller.1", e.getMessage()), e);
            return AjaxResult.error(Messages.get("message.consumer.asset.controller.oss_upload_controller.2"));
        }
    }
}
