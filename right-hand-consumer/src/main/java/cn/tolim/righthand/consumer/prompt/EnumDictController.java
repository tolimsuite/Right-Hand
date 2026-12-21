package cn.tolim.righthand.consumer.prompt;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.prompt.dto.EnumDictListRequest;
import cn.tolim.righthand.application.core.prompt.service.IEnumDictService;
import cn.tolim.righthand.application.core.prompt.vo.EnumDictGroupVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/dict")
public class EnumDictController extends BaseController {

    @Resource
    private IEnumDictService enumDictService;

    @PostMapping("/enum/list")
    public AjaxResult enumList(@Valid @RequestBody EnumDictListRequest request) {
        List<EnumDictGroupVO> data = enumDictService.listEnums(request);
        return AjaxResult.success(data);
    }
}
