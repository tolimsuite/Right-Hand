package cn.tolim.righthand.communal.moderation;

import lombok.Data;

@Data
public class ModerationRequest {
    private byte[] fileContent;

    private String fileUrl;

    private String fileName;

    private String bizSource;

    private Long userId;
}
