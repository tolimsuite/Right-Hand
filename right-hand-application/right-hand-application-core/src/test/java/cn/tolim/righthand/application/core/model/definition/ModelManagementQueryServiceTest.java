package cn.tolim.righthand.application.core.model.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.relay.OfficialRelayService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ModelManagementQueryServiceTest {
    private final IRightHandAiProviderService providers = mock(IRightHandAiProviderService.class);
    private final IRightHandAiModelService models = mock(IRightHandAiModelService.class);
    private final IRightHandAiModelFuncConfigService pools = mock(IRightHandAiModelFuncConfigService.class);
    private final ModelDefinitionService definitions = mock(ModelDefinitionService.class);
    private final OfficialRelayService relay = mock(OfficialRelayService.class);
    private final RightHandAiModelMapper modelMapper = mock(RightHandAiModelMapper.class);
    private ModelManagementQueryService service;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), RightHandAiModel.class);
    }

    @BeforeEach
    void setUp() {
        service = new ModelManagementQueryService(providers, models, pools, definitions, relay, modelMapper);
    }

    @Test
    @SuppressWarnings("unchecked")
    void projectsRemarkIntoManagementPageRows() {
        String remark = "Kimi K3.2 Flash 文本模型，支持 100 万 tokens 上下文、图片与视频理解及深度思考。";
        RightHandAiModel row = new RightHandAiModel();
        row.setId(136L);
        row.setProviderId(3L);
        row.setModelCode("kimi-k3.2-flash");
        row.setModelName("Kimi K3.2 Flash");
        row.setModelType("text");
        row.setGenerateMode("text");
        row.setStatus("0");
        row.setRemark(remark);
        row.setCapabilities(List.of());
        when(models.list(any(Wrapper.class))).thenReturn(List.of(row));
        when(relay.activeOfficialPageIds(List.of(row))).thenReturn(Set.of());

        ArgumentCaptor<LambdaQueryWrapper<RightHandAiModel>> queryCaptor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        ModelManagementQueryService.ModelPage page = service.page(3L, 1, 20, null, null, "text_only", null, null);

        verify(models).list(queryCaptor.capture());
        assertTrue(queryCaptor.getValue().getSqlSelect().contains("remark"));
        assertEquals(1, page.rows().size());
        assertEquals(136L, page.rows().get(0).id());
        assertEquals("Kimi K3.2 Flash", page.rows().get(0).modelName());
        assertEquals(remark, page.rows().get(0).remark());
        assertEquals(1L, page.total());
    }
}
