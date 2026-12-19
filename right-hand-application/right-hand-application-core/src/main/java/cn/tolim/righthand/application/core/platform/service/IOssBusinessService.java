package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.dto.OssUploadResponse;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface IOssBusinessService {
    List<OssUploadResponse> uploadList(List<MultipartFile> files, String customDir);

    void deleteListByUrl(List<String> fileUrls);
}
