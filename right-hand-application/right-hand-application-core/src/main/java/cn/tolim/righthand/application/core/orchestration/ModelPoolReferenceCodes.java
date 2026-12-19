package cn.tolim.righthand.application.core.orchestration;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelAlias;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelAliasMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ModelPoolReferenceCodes {
    private final IRightHandAiModelService models;
    private final RightHandAiModelAliasMapper aliases;

    public List<String> resolve(Collection<Long> ids) {
        if (ids.isEmpty()) return List.of();
        var codes = new LinkedHashSet<String>();
        models.list(Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(RightHandAiModel::getModelCode)
                        .in(RightHandAiModel::getId, ids))
                .forEach(model -> codes.add(model.getModelCode()));
        aliases.selectList(Wrappers.<RightHandAiModelAlias>lambdaQuery()
                        .select(RightHandAiModelAlias::getLegacyModelCode)
                        .in(RightHandAiModelAlias::getModelId, ids))
                .forEach(alias -> codes.add(alias.getLegacyModelCode()));
        return codes.stream().filter(code -> code != null && !code.isBlank()).toList();
    }
}
