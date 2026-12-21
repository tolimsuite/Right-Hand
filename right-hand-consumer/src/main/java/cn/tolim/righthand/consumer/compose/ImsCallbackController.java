package cn.tolim.righthand.consumer.compose;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.compose.service.ImsCallbackService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.consumer.compose.dto.ImsCallbackRequest;
import cn.tolim.righthand.support.result.AjaxResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/media/callback")
@RequiredArgsConstructor
public class ImsCallbackController {
    private final ImsCallbackService callbackService;

    @Anonymous
    @CryptoIgnore
    @PostMapping("/ims")
    public AjaxResult onCallback(@RequestBody(required = false) ImsCallbackRequest request) {
        callbackService.handle(
                request == null ? null : request.getJobId(),
                request == null
                        ? null
                        : jsonText(
                                request.getMessageBody() != null
                                        ? request.getMessageBody()
                                        : request.getEventMessage()),
                request == null ? null : jsonText(request.getUserData()));
        return AjaxResult.success();
    }

    private String jsonText(com.fasterxml.jackson.databind.JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        return node.isTextual() ? node.asText() : node.toString();
    }
}
