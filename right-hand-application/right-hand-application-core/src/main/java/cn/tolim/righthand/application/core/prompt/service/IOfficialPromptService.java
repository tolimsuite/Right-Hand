package cn.tolim.righthand.application.core.prompt.service;

import cn.tolim.righthand.application.core.prompt.dto.OfficialPromptItemDetailRequest;
import cn.tolim.righthand.application.core.prompt.dto.OfficialPromptItemListRequest;
import cn.tolim.righthand.application.core.prompt.vo.OfficialPromptCategoryVO;
import cn.tolim.righthand.application.core.prompt.vo.OfficialPromptItemVO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import java.util.List;

public interface IOfficialPromptService {

    List<OfficialPromptCategoryVO> listCategories();

    IPage<OfficialPromptItemVO> listItems(OfficialPromptItemListRequest request);

    OfficialPromptItemVO getItemDetail(OfficialPromptItemDetailRequest request);
}
