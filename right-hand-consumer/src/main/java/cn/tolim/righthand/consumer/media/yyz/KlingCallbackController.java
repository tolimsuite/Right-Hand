package cn.tolim.righthand.consumer.media.yyz;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.media.dto.KlingCallbackContext;
import cn.tolim.righthand.application.core.media.service.KlingCallbackResult;
import cn.tolim.righthand.application.core.media.service.KlingCallbackService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Enumeration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/media/callback")
@RequiredArgsConstructor
@Tag(
        name = "Kling task callback",
        description = "Receives Kling task status notifications and verifies their signatures")
public class KlingCallbackController {

    private final KlingCallbackService klingCallbackService;

    @Anonymous
    @CryptoIgnore
    @PostMapping("/kling")
    @Operation(
            summary = "Receives Kling callbacks",
            description =
                    "Verifies the signature using the raw request body and idempotently finalizes the task status")
    public ResponseEntity<Void> onCallback(@RequestBody(required = false) String rawBody, HttpServletRequest request) {
        KlingCallbackContext context = new KlingCallbackContext();
        Enumeration<String> names = request.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            context.putHeader(name, request.getHeader(name));
        }
        KlingCallbackResult result = klingCallbackService.handleKlingCallback(rawBody, context);
        return switch (result) {
            case ACCEPTED -> ResponseEntity.ok().build();
            case INVALID_SIGNATURE_OR_PAYLOAD ->
                ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
            case RETRYABLE_INTERNAL ->
                ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        };
    }
}
