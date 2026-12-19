package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.dto.OssUploadResponse;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

public interface IAdminUploadService {
    OssUploadResponse uploadOne(MultipartFile file);

    List<OssUploadResponse> uploadList(List<MultipartFile> files);

    OssUploadResponse uploadAvatar(MultipartFile file);
}
