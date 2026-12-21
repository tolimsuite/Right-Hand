package cn.tolim.righthand.consumer.compose;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.compose.service.MpsCallbackService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/media/callback")
@RequiredArgsConstructor
public class MpsCallbackController {

    private final MpsCallbackService mpsCallbackService;

    @Anonymous
    @CryptoIgnore
    @PostMapping("/mps")
    public AjaxResult onMpsCallback(@RequestBody(required = false) String rawBody, HttpServletRequest httpRequest) {
        mpsCallbackService.handleMpsCallback(rawBody);
        return AjaxResult.success();
    }
}
