package cn.tolim.righthand.consumer.faq;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.faq.dto.FaqDetailRequest;
import cn.tolim.righthand.application.core.faq.dto.FaqListRequest;
import cn.tolim.righthand.application.core.faq.service.IFaqService;
import cn.tolim.righthand.application.core.faq.vo.FaqDetailVO;
import cn.tolim.righthand.application.core.faq.vo.FaqListItemVO;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/faq")
public class FaqController extends BaseController {
    @Resource
    private IFaqService faqService;

    @Anonymous
    @PostMapping("/list")
    public AjaxResult list(@RequestBody(required = false) FaqListRequest request) {
        IPage<FaqListItemVO> page = faqService.listFaqs(request);
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", page.getRecords());
        ajax.put("total", page.getTotal());
        ajax.put("pageNum", page.getCurrent());
        ajax.put("pageSize", page.getSize());
        return ajax;
    }

    @Anonymous
    @PostMapping("/detail")
    public AjaxResult detail(@Valid @RequestBody FaqDetailRequest request) {
        FaqDetailVO data = faqService.getFaqDetail(request);
        return AjaxResult.success(data);
    }
}
