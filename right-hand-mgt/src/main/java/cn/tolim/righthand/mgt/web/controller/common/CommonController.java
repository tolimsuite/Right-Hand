package cn.tolim.righthand.mgt.web.controller.common;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.platform.domain.dto.OssUploadResponse;
import cn.tolim.righthand.application.core.platform.service.IAdminUploadService;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.communal.utils.file.FileUtils;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping(API_PATH + "/common")
@RequiredArgsConstructor
public class CommonController {
    private static final Logger log = LoggerFactory.getLogger(CommonController.class);

    private final IAdminUploadService adminUploadService;

    private static final String FILE_DELIMITER = ",";

    @GetMapping("/download")
    public void fileDownload(
            String fileName, Boolean delete, HttpServletResponse response, HttpServletRequest request) {
        try {
            if (!FileUtils.checkAllowDownload(fileName)) {
                throw new Exception(Messages.get("error.mgt.web.controller.common.common_controller.1", fileName));
            }
            String realFileName = System.currentTimeMillis() + fileName.substring(fileName.indexOf("_") + 1);
            String filePath = RightHandAppConfig.getDownloadPath() + fileName;

            response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
            FileUtils.setAttachmentResponseHeader(response, realFileName);
            FileUtils.writeBytes(filePath, response.getOutputStream());
            if (delete) {
                FileUtils.deleteFile(filePath);
            }
        } catch (Exception e) {
            log.error(Messages.get("log.mgt.web.controller.common.common_controller.1"), e);
        }
    }

    @PreAuthorize("@ss.isBackendUser()")
    @PostMapping("/upload")
    public AjaxResult uploadFile(@RequestParam("file") MultipartFile file) {
        try {
            OssUploadResponse response = adminUploadService.uploadOne(file);
            AjaxResult ajax = AjaxResult.success();
            ajax.put("url", response.getUrl());
            ajax.put("fileName", response.getFileName());
            ajax.put("newFileName", FileUtils.getName(response.getFileName()));
            ajax.put("originalFilename", response.getOriginalFileName());
            return ajax;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.mgt.web.controller.common.common_controller.2",
                            file == null ? null : file.getOriginalFilename(),
                            e.getClass().getSimpleName()),
                    e);
            return AjaxResult.error(Messages.get("message.mgt.web.controller.common.common_controller.1"));
        }
    }

    @PreAuthorize("@ss.isBackendUser()")
    @PostMapping("/uploads")
    public AjaxResult uploadFiles(@RequestParam("files") List<MultipartFile> files) {
        try {
            List<String> urls = new ArrayList<String>();
            List<String> fileNames = new ArrayList<String>();
            List<String> newFileNames = new ArrayList<String>();
            List<String> originalFilenames = new ArrayList<String>();
            List<OssUploadResponse> responses = adminUploadService.uploadList(files);
            for (OssUploadResponse response : responses) {
                urls.add(response.getUrl());
                fileNames.add(response.getFileName());
                newFileNames.add(FileUtils.getName(response.getFileName()));
                originalFilenames.add(response.getOriginalFileName());
            }
            AjaxResult ajax = AjaxResult.success();
            ajax.put("urls", StringUtils.join(urls, FILE_DELIMITER));
            ajax.put("fileNames", StringUtils.join(fileNames, FILE_DELIMITER));
            ajax.put("newFileNames", StringUtils.join(newFileNames, FILE_DELIMITER));
            ajax.put("originalFilenames", StringUtils.join(originalFilenames, FILE_DELIMITER));
            return ajax;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.mgt.web.controller.common.common_controller.3",
                            files == null ? 0 : files.size(),
                            e.getClass().getSimpleName()),
                    e);
            return AjaxResult.error(Messages.get("message.mgt.web.controller.common.common_controller.1"));
        }
    }

    @GetMapping("/download/resource")
    public void resourceDownload(String resource, HttpServletRequest request, HttpServletResponse response)
            throws Exception {
        try {
            if (!FileUtils.checkAllowDownload(resource)) {
                throw new Exception(Messages.get("error.mgt.web.controller.common.common_controller.2", resource));
            }
            String localPath = RightHandAppConfig.getProfile();
            String downloadPath = localPath + FileUtils.stripPrefix(resource);
            String downloadName = StringUtils.substringAfterLast(downloadPath, "/");
            response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
            FileUtils.setAttachmentResponseHeader(response, downloadName);
            FileUtils.writeBytes(downloadPath, response.getOutputStream());
        } catch (Exception e) {
            log.error(Messages.get("log.mgt.web.controller.common.common_controller.1"), e);
        }
    }
}
