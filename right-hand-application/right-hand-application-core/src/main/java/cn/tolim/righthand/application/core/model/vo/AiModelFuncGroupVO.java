package cn.tolim.righthand.application.core.model.vo;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

@Data
public class AiModelFuncGroupVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private String funcCode;

    private String funcName;

    private String modelType;

    private String generateMode;

    private String defaultModelCode;

    private List<AiModelVO> models = new ArrayList<>();
}
