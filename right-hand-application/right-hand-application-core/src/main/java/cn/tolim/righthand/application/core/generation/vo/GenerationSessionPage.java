package cn.tolim.righthand.application.core.generation.vo;

import java.util.Date;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GenerationSessionPage {
    private List<Item> items;
    private long total;
    private int pageNum;
    private int pageSize;

    @Data
    @Builder
    public static class Item {
        private Object sessionId;
        private Object workspaceId;
        private String nodeObjectId;
        private Object projectId;
        private Object episodeId;
        private String title;
        private Object lastMessageSeq;
        private Date lastActiveTime;
    }
}
