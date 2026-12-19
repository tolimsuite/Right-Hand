package cn.tolim.righthand.application.core.upgrade.dto;

import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

@Data
public class HttpsCertificateUploadDto {

    private MultipartFile certificate;

    private MultipartFile privateKey;

    private String configPath;

    private String httpsPublicDomain;

    private String httpsAdminDomain;
}
