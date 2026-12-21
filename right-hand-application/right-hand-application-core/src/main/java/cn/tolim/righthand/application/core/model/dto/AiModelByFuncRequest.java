package cn.tolim.righthand.application.core.model.dto;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.NotEmpty;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.Data;

@Data
public class AiModelByFuncRequest {
    @NotEmpty(message = "{validation.application_core.model.dto.ai_model_by_func_request.1}")
    private List<String> funcCodes;

    private Long projectId;

    private Long episodeId;

    public List<String> resolveFuncCodes() {
        Set<String> ordered = new LinkedHashSet<>();
        if (funcCodes != null) {
            for (String code : funcCodes) {
                if (StrUtil.isNotBlank(code)) {
                    ordered.add(code.trim());
                }
            }
        }
        return new ArrayList<>(ordered);
    }
}
