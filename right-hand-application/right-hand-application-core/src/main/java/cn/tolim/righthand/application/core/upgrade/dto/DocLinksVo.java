package cn.tolim.righthand.application.core.upgrade.dto;

import java.io.Serializable;
import lombok.Data;

@Data
public class DocLinksVo implements Serializable {

    private static final long serialVersionUID = 1L;

    private String docsUrl;

    private String promptDocsUrl;

    private String refreshedAt;
}
