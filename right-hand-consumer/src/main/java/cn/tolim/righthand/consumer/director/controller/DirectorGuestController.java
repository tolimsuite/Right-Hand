package cn.tolim.righthand.consumer.director.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.director.DirectorException;
import cn.tolim.righthand.application.core.director.DirectorSessionService;
import cn.tolim.righthand.application.core.director.dto.DirectorRequests;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.communal.integration.crypto.annotation.CryptoIgnore;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Anonymous
@RestController
@RequestMapping(API_PATH + "/user/studio/director/virtual-camera")
@RequiredArgsConstructor
public class DirectorGuestController {
    private final DirectorSessionService sessions;

    @PostMapping("/session/join")
    public AjaxResult join(@Valid @RequestBody DirectorRequests.Join request, HttpServletRequest http) {
        return AjaxResult.success(sessions.join(
                request, DirectorClientAddress.resolve(http.getRemoteAddr(), http.getHeader("X-Real-IP"))));
    }

    @PostMapping("/session/state")
    public AjaxResult state(@Valid @RequestBody DirectorRequests.Session request, HttpServletRequest http) {
        String grant = http.getHeader("X-Virtual-Camera-Grant");
        return AjaxResult.success(sessions.state(request.getSessionId(), grant == null ? user() : null, grant));
    }

    @PostMapping("/session/ticket")
    public AjaxResult ticket(@Valid @RequestBody DirectorRequests.Session request, HttpServletRequest http) {
        String grant = http.getHeader("X-Virtual-Camera-Grant");
        return AjaxResult.success(sessions.ticket(request.getSessionId(), grant == null ? user() : null, grant));
    }

    @CryptoIgnore
    @GetMapping(value = "/ws", headers = "Upgrade!=websocket")
    public ResponseEntity<Void> upgradeRequired() {
        return ResponseEntity.status(426).build();
    }

    private Long user() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof LoginUser login))
            throw new DirectorException(
                    "AUTH_REQUIRED",
                    401,
                    Messages.get("error.application_core.billing.service.impl.billing_quote_service_impl.1"));
        return login.getUserId();
    }
}
