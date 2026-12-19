package cn.tolim.righthand.communal.integration.mail.controller;

import cn.tolim.righthand.communal.integration.mail.core.MailTemplateFactory;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/mail/config")
public class MailConfigController {

    @Autowired
    private MailTemplateFactory mailTemplateFactory;

    @PreAuthorize("@ss.hasPermi('mail:config:refresh')")
    @PostMapping("/refresh")
    public AjaxResult refresh() {
        mailTemplateFactory.refresh();
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('mail:config:query')")
    @GetMapping("/current")
    public AjaxResult getCurrentConfig() {
        Map<String, String> config = mailTemplateFactory.getCurrentConfig();
        return AjaxResult.success(config);
    }
}
