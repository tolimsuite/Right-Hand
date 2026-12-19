package cn.tolim.righthand.communal.oss.entity;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class UploadResult {

    private String url;

    private String filename;
}
