package cn.tolim.righthand.application.core.notice.service;

import cn.tolim.righthand.application.core.notice.dto.NoticeDetailRequest;
import cn.tolim.righthand.application.core.notice.dto.NoticeListRequest;
import cn.tolim.righthand.application.core.notice.vo.NoticeDetailVO;
import cn.tolim.righthand.application.core.notice.vo.NoticeListItemVO;
import com.baomidou.mybatisplus.core.metadata.IPage;

public interface INoticeService {
    IPage<NoticeListItemVO> listNotices(NoticeListRequest request);

    NoticeDetailVO getNoticeDetail(NoticeDetailRequest request);
}
