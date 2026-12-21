package cn.tolim.righthand.consumer.media.yyz;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.media.dto.ViduCallbackContext;
import cn.tolim.righthand.application.core.media.service.ViduCallbackService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Enumeration;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/media/callback")
@RequiredArgsConstructor
public class ViduCallbackController {

    private final ViduCallbackService viduCallbackService;

    @Anonymous
    @CryptoIgnore
    @PostMapping("/vidu")
    public AjaxResult onViduCallback(@RequestBody(required = false) String rawBody, HttpServletRequest httpRequest) {
        viduCallbackService.handleViduCallback(rawBody, buildContext(httpRequest));
        return AjaxResult.success();
    }

    private ViduCallbackContext buildContext(HttpServletRequest request) {
        ViduCallbackContext context = new ViduCallbackContext();
        Enumeration<String> headerNames = request.getHeaderNames();
        if (headerNames == null) {
            return context;
        }
        while (headerNames.hasMoreElements()) {
            String name = headerNames.nextElement();
            context.putHeader(name, request.getHeader(name));
        }
        return context;
    }
}
