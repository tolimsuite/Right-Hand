package cn.tolim.righthand.consumer.notice;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.notice.dto.NoticeDetailRequest;
import cn.tolim.righthand.application.core.notice.dto.NoticeListRequest;
import cn.tolim.righthand.application.core.notice.service.INoticeService;
import cn.tolim.righthand.application.core.notice.vo.NoticeDetailVO;
import cn.tolim.righthand.application.core.notice.vo.NoticeListItemVO;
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
@RequestMapping(API_PATH + "/user/notice")
public class NoticeController extends BaseController {
    @Resource
    private INoticeService noticeService;

    @Anonymous
    @PostMapping("/list")
    public AjaxResult list(@RequestBody(required = false) NoticeListRequest request) {
        IPage<NoticeListItemVO> page = noticeService.listNotices(request);
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", page.getRecords());
        ajax.put("total", page.getTotal());
        ajax.put("pageNum", page.getCurrent());
        ajax.put("pageSize", page.getSize());
        return ajax;
    }

    @Anonymous
    @PostMapping("/detail")
    public AjaxResult detail(@Valid @RequestBody NoticeDetailRequest request) {
        NoticeDetailVO data = noticeService.getNoticeDetail(request);
        return AjaxResult.success(data);
    }
}
