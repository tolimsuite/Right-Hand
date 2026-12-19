package cn.tolim.righthand.application.core.service;

import cn.tolim.righthand.application.core.domain.dto.GenResultCallbackDTO;

public interface IGenResultCallbackService {

    boolean handleGenResult(GenResultCallbackDTO dto);

    boolean fillResultUrl(Long recordId, String fileUrl, String category);
}
