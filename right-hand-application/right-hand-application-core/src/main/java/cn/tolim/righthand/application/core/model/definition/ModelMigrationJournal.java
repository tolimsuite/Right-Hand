package cn.tolim.righthand.application.core.model.definition;

import cn.hutool.core.bean.BeanUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiBusinessModelBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelAlias;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelCapability;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelMigration;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelProtocolBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiBusinessModelBindingMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelAliasMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelCapabilityMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelFuncConfigMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelMigrationMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelProtocolBindingMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiVoiceLibraryMapper;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONWriter;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ModelMigrationJournal {
    private final RightHandAiModelMigrationMapper journal;
    private final RightHandAiModelMapper models;
    private final RightHandAiModelCapabilityMapper capabilities;
    private final RightHandAiModelProtocolBindingMapper routes;
    private final RightHandAiModelAliasMapper aliases;
    private final RightHandAiBusinessModelBindingMapper businesses;
    private final RightHandAiModelFuncConfigMapper functions;
    private final RightHandAiVoiceLibraryMapper voices;
    private final ModelMigrationReferences references;

    @Data
    public static class Snapshot {
        private List<Long> modelIds;
        private List<RightHandAiModel> models;
        private List<RightHandAiModelCapability> capabilities;
        private List<RightHandAiModelProtocolBinding> routes;
        private List<RightHandAiModelAlias> aliases;
        private List<RightHandAiBusinessModelBinding> businesses;
        private List<RightHandAiModelFuncConfig> functions;
        private List<RightHandAiVoiceLibrary> voices;
        private Map<String, List<Map<String, Object>>> references;
    }

    public RightHandAiModelMigration find(String key) {
        return journal.selectOne(Wrappers.<RightHandAiModelMigration>lambdaQuery()
                .eq(RightHandAiModelMigration::getRequestKey, key)
                .last("FOR UPDATE"));
    }

    public List<RightHandAiModelMigration> recent() {
        return journal.selectList(Wrappers.<RightHandAiModelMigration>lambdaQuery()
                .select(
                        RightHandAiModelMigration::getId,
                        RightHandAiModelMigration::getStatus,
                        RightHandAiModelMigration::getAffectedModels,
                        RightHandAiModelMigration::getCreateTime,
                        RightHandAiModelMigration::getCreateBy,
                        RightHandAiModelMigration::getUpdateTime,
                        RightHandAiModelMigration::getUpdateBy)
                .orderByDesc(RightHandAiModelMigration::getId)
                .last("LIMIT 50"));
    }

    public String capture(List<Long> ids) {
        Snapshot snapshot = new Snapshot();
        snapshot.setModelIds(ids.stream().sorted().toList());
        snapshot.setModels(models.selectList(Wrappers.<RightHandAiModel>lambdaQuery()
                .in(RightHandAiModel::getId, ids)
                .orderByAsc(RightHandAiModel::getId)));
        snapshot.setCapabilities(capabilities.selectList(Wrappers.<RightHandAiModelCapability>lambdaQuery()
                .in(RightHandAiModelCapability::getModelId, ids)
                .orderByAsc(RightHandAiModelCapability::getId)));
        snapshot.setRoutes(routes.selectList(Wrappers.<RightHandAiModelProtocolBinding>lambdaQuery()
                .in(RightHandAiModelProtocolBinding::getModelId, ids)
                .orderByAsc(RightHandAiModelProtocolBinding::getId)));
        snapshot.setAliases(aliases.selectList(Wrappers.<RightHandAiModelAlias>lambdaQuery()
                .in(RightHandAiModelAlias::getModelId, ids)
                .orderByAsc(RightHandAiModelAlias::getId)));
        snapshot.setBusinesses(businesses.selectList(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                .in(RightHandAiBusinessModelBinding::getModelId, ids)
                .orderByAsc(RightHandAiBusinessModelBinding::getId)));
        snapshot.setFunctions(functions
                .selectList(Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                        .orderByAsc(RightHandAiModelFuncConfig::getId)
                        .last("FOR UPDATE"))
                .stream()
                .filter(row -> row.getModelIds() != null
                        && JSON.parseArray(row.getModelIds(), Long.class).stream()
                                .anyMatch(ids::contains))
                .toList());
        snapshot.setVoices(voices.selectList(Wrappers.<RightHandAiVoiceLibrary>lambdaQuery()
                .in(RightHandAiVoiceLibrary::getModelId, ids)
                .orderByAsc(RightHandAiVoiceLibrary::getId)
                .last("FOR UPDATE")));
        snapshot.setReferences(references.capture(snapshot.getModels()));
        return JSON.toJSONString(snapshot, JSONWriter.Feature.WriteMapNullValue);
    }

    public void record(String key, String digest, String before, String after, int count, String actor) {
        RightHandAiModelMigration entry = new RightHandAiModelMigration();
        entry.setRequestKey(key);
        entry.setRequestDigest(digest);
        entry.setStatus("APPLIED");
        entry.setBeforeJson(before);
        entry.setAfterJson(after);
        entry.setAffectedModels(count);
        entry.setCreateBy(actor);
        entry.setCreateTime(DateUtils.getNowDate());
        journal.insert(entry);
    }

    @Transactional(rollbackFor = Exception.class)
    public int rollback(Long id, String actor) {
        RightHandAiModelMigration entry = journal.selectOne(Wrappers.<RightHandAiModelMigration>lambdaQuery()
                .eq(RightHandAiModelMigration::getId, id)
                .last("FOR UPDATE"));
        if (entry == null) throw new ServiceException("迁移记录不存在");
        if ("ROLLED_BACK".equals(entry.getStatus())) return entry.getAffectedModels();
        if (!"APPLIED".equals(entry.getStatus())) throw new ServiceException("迁移状态不支持回滚");
        Snapshot before = JSON.parseObject(entry.getBeforeJson(), Snapshot.class);
        Snapshot after = JSON.parseObject(entry.getAfterJson(), Snapshot.class);
        models.selectList(Wrappers.<RightHandAiModel>lambdaQuery()
                .in(RightHandAiModel::getId, before.getModelIds())
                .orderByAsc(RightHandAiModel::getId)
                .last("FOR UPDATE"));
        var expected = JSON.parseObject(entry.getAfterJson());
        var actual = JSON.parseObject(capture(before.getModelIds()));
        var knownReferences = expected.getJSONObject("references");
        var currentReferences = actual.getJSONObject("references");
        if (knownReferences != null && currentReferences != null) {
            currentReferences.keySet().retainAll(knownReferences.keySet());
        }
        if (!Objects.equals(expected, actual)) throw new ServiceException("迁移后配置已有变化，请先核对差异，不能直接回滚");
        for (RightHandAiModel original : before.getModels()) {
            long currentVersion = after.getModels().stream()
                    .filter(row -> Objects.equals(row.getId(), original.getId()))
                    .map(row -> row.getConfigVersion() == null ? 0L : row.getConfigVersion())
                    .findFirst()
                    .orElse(0L);
            original.setConfigVersion(currentVersion + 1);
            original.setUpdateBy(actor);
            original.setUpdateTime(DateUtils.getNowDate());
            restore(models, original, RightHandAiModel.class);
        }
        capabilities.delete(Wrappers.<RightHandAiModelCapability>lambdaQuery()
                .in(RightHandAiModelCapability::getModelId, before.getModelIds()));
        routes.delete(Wrappers.<RightHandAiModelProtocolBinding>lambdaQuery()
                .in(RightHandAiModelProtocolBinding::getModelId, before.getModelIds()));
        aliases.delete(Wrappers.<RightHandAiModelAlias>lambdaQuery()
                .in(RightHandAiModelAlias::getModelId, before.getModelIds()));
        businesses.delete(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                .in(RightHandAiBusinessModelBinding::getModelId, before.getModelIds()));
        before.getCapabilities().forEach(capabilities::insert);
        before.getRoutes().forEach(routes::insert);
        before.getAliases().forEach(aliases::insert);
        before.getBusinesses().forEach(businesses::insert);
        for (var function : before.getFunctions()) restore(functions, function, RightHandAiModelFuncConfig.class);
        for (var voice : before.getVoices()) restore(voices, voice, RightHandAiVoiceLibrary.class);
        references.restore(before.getReferences(), before.getModelIds());
        entry.setStatus("ROLLED_BACK");
        entry.setUpdateBy(actor);
        entry.setUpdateTime(DateUtils.getNowDate());
        journal.updateById(entry);
        return entry.getAffectedModels();
    }

    private static <T> void restore(BaseMapper<T> mapper, T row, Class<T> type) {
        var table = TableInfoHelper.getTableInfo(type);
        UpdateWrapper<T> update = new UpdateWrapper<>();
        update.eq(table.getKeyColumn(), BeanUtil.getProperty(row, table.getKeyProperty()));
        table.getFieldList()
                .forEach(field -> update.set(field.getColumn(), BeanUtil.getProperty(row, field.getProperty())));
        mapper.update(null, update);
    }
}
