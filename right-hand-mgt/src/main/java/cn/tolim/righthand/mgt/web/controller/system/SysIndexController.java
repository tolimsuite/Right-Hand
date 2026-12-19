package cn.tolim.righthand.mgt.web.controller.system;

import cn.tolim.righthand.communal.utils.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SysIndexController {
    @RequestMapping("/")
    public String index() {
        return StringUtils.format("error");
    }
}
