package cn.tolim.righthand.application.core.platform.domain.model;

import java.util.List;
import lombok.Data;

@Data
public class ModelParameterRule {
    private String label;
    private String match;
    private List<Condition> conditions;
    private List<Action> actions;

    @Data
    public static class Condition {
        private String match;
        private List<Condition> conditions;
        private String field;
        private String operator;
        private Object value;
    }

    @Data
    public static class Action {
        private String field;
        private String operator;
        private Object value;
        private String valueField;
    }
}
