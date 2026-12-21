package cn.tolim.righthand.mgt.web.controller.system;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.communal.utils.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH)
public class SysIndexController {
    @RequestMapping("/")
    public String index() {
        return StringUtils.format("error");
    }
}
