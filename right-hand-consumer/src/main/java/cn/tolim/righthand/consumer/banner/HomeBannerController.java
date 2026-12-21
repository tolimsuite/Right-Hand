package cn.tolim.righthand.consumer.banner;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.banner.dto.HomeBannerListRequest;
import cn.tolim.righthand.application.core.banner.service.IHomeBannerService;
import cn.tolim.righthand.application.core.banner.vo.HomeBannerVO;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.result.AjaxResult;
import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/user/home/banner")
public class HomeBannerController extends BaseController {
    @Resource
    private IHomeBannerService homeBannerService;

    @Anonymous
    @PostMapping("/list")
    public AjaxResult list(@RequestBody(required = false) HomeBannerListRequest request) {
        IPage<HomeBannerVO> page = homeBannerService.listEnabledBanners(request);
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", page.getRecords());
        ajax.put("total", page.getTotal());
        ajax.put("pageNum", page.getCurrent());
        ajax.put("pageSize", page.getSize());
        return ajax;
    }
}
