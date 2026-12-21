package cn.tolim.righthand.consumer.prompt;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.prompt.dto.OfficialPromptItemDetailRequest;
import cn.tolim.righthand.application.core.prompt.dto.OfficialPromptItemListRequest;
import cn.tolim.righthand.application.core.prompt.service.IOfficialPromptService;
import cn.tolim.righthand.application.core.prompt.vo.OfficialPromptCategoryVO;
import cn.tolim.righthand.application.core.prompt.vo.OfficialPromptItemVO;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.metadata.IPage;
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
@RequestMapping(API_PATH + "/user/prompt/official")
public class OfficialPromptController extends BaseController {

    @Resource
    private IOfficialPromptService officialPromptService;

    @PostMapping("/category/list")
    public AjaxResult categoryList() {
        List<OfficialPromptCategoryVO> data = officialPromptService.listCategories();
        return AjaxResult.success(data);
    }

    @PostMapping("/item/list")
    public AjaxResult itemList(@RequestBody OfficialPromptItemListRequest request) {
        IPage<OfficialPromptItemVO> page = officialPromptService.listItems(request);
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", page.getRecords());
        ajax.put("total", page.getTotal());
        ajax.put("pageNum", page.getCurrent());
        ajax.put("pageSize", page.getSize());
        return ajax;
    }

    @PostMapping("/item/detail")
    public AjaxResult itemDetail(@Valid @RequestBody OfficialPromptItemDetailRequest request) {
        OfficialPromptItemVO data = officialPromptService.getItemDetail(request);
        return AjaxResult.success(data);
    }
}
