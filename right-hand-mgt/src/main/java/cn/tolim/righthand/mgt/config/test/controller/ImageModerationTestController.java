package cn.tolim.righthand.mgt.config.test.controller;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.moderation.ModerationResult;
import cn.tolim.righthand.mgt.config.test.tester.ImageModerationTester;
import cn.tolim.righthand.support.result.AjaxResult;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@RestController
@RequestMapping("/right-hand-config/imgmoderation")
@RequiredArgsConstructor
public class ImageModerationTestController extends BaseController {

    private final ImageModerationTester imageModerationTester;

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @PostMapping("/test")
    public AjaxResult testImageModeration(
            @RequestPart(value = "file", required = false) MultipartFile file,
            @RequestPart("payloadJson") String payloadJson) {
        Map<String, Object> payload = parsePayload(payloadJson);
        String fileUrl = payload.get("fileUrl") == null ? null : String.valueOf(payload.get("fileUrl"));

        try {
            byte[] bytes = readBytes(file);
            String fileName = (file == null) ? null : file.getOriginalFilename();
            ModerationResult result = imageModerationTester.moderateForTest(payload, bytes, fileName, fileUrl);
            return AjaxResult.success(result);
        } catch (IllegalArgumentException e) {
            log.error("图片审查测试入参异常, error={}", e.getMessage());
            return AjaxResult.error(e.getMessage());
        } catch (Exception e) {
            log.error("图片审查测试执行异常, error={}", e.getMessage(), e);
            return AjaxResult.error("图片审查测试失败");
        }
    }

    private Map<String, Object> parsePayload(String payloadJson) {
        if (StrUtil.isBlank(payloadJson)) {
            return new HashMap<>();
        }
        try {
            JSONObject json = JSON.parseObject(payloadJson);
            return json == null ? new HashMap<>() : json;
        } catch (Exception e) {
            log.error("图片审查测试配置解析失败, error={}", e.getMessage());
            return new HashMap<>();
        }
    }

    private byte[] readBytes(MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            return null;
        }
        return file.getBytes();
    }
}
