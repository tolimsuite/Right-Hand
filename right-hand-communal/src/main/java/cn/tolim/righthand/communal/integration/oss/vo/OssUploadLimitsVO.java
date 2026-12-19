package cn.tolim.righthand.communal.integration.oss.vo;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

@Data
public class OssUploadLimitsVO {
    private List<TypeLimit> typeLimits = new ArrayList<>();

    private long globalMaxSizeMb;

    private String globalAllowedExtensions;

    @Data
    public static class TypeLimit {
        private String name;

        private long maxSizeMb;

        private List<String> extensions = new ArrayList<>();
    }
}
