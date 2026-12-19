package cn.tolim.righthand.application.core.upgrade.service;

import cn.tolim.righthand.application.core.upgrade.dto.OfficialAssetsStatusVo;
import org.springframework.web.multipart.MultipartFile;

public interface IOfficialAssetsService {

    OfficialAssetsStatusVo getStatus();

    OfficialAssetsStatusVo install(MultipartFile file);
}
