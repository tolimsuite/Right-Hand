package cn.tolim.righthand.application.core.faq.service;

import cn.tolim.righthand.application.core.faq.dto.FaqDetailRequest;
import cn.tolim.righthand.application.core.faq.dto.FaqListRequest;
import cn.tolim.righthand.application.core.faq.vo.FaqDetailVO;
import cn.tolim.righthand.application.core.faq.vo.FaqListItemVO;
import com.baomidou.mybatisplus.core.metadata.IPage;

public interface IFaqService {
    IPage<FaqListItemVO> listFaqs(FaqListRequest request);

    FaqDetailVO getFaqDetail(FaqDetailRequest request);
}
