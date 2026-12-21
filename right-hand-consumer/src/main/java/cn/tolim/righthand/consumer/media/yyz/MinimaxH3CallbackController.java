package cn.tolim.righthand.consumer.media.yyz;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.media.service.MinimaxH3CallbackService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import java.util.Collections;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/media/callback")
@RequiredArgsConstructor
public class MinimaxH3CallbackController {

    private final MinimaxH3CallbackService minimaxH3CallbackService;

    @Anonymous
    @CryptoIgnore
    @PostMapping("/minimax-h3")
    public ResponseEntity<Map<String, String>> onCallback(@RequestBody(required = false) String rawBody) {
        String challenge = minimaxH3CallbackService.handleCallback(rawBody);
        if (challenge != null) {
            return ResponseEntity.ok(Map.of("challenge", challenge));
        }
        return ResponseEntity.ok(Collections.emptyMap());
    }
}
