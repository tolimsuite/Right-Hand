package cn.tolim.righthand.application.core.model.definition;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.heart.HeartModelRouteService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelAliasMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ModelDefinitionServiceTest {
    private final IRightHandAiModelService models = mock(IRightHandAiModelService.class);
    private final HeartModelRouteService heartRoutes = mock(HeartModelRouteService.class);
    private final IRightHandConfigService configService = mock(IRightHandConfigService.class);
    private ModelDefinitionService service;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();
        service = new ModelDefinitionService(
                models,
                mock(RightHandAiModelAliasMapper.class),
                mock(ModelBusinessBindingService.class),
                mock(IRightHandAiProviderService.class),
                objectMapper,
                heartRoutes,
                new ModelCapabilityOverrideService(configService, objectMapper));
    }

    @Test
    void saveRequiresAHeartRoute() {
        RightHandAiModel model = new RightHandAiModel();
        model.setModelCode("right-hand-model");

        ServiceException failure = assertThrows(ServiceException.class, () -> service.save(model, true));

        assertTrue(failure.getMessage().contains("Heart 模型路由键"));
    }

    @Test
    void saveRequiresCapabilityDefinitionsFromHeart() {
        RightHandAiModel model = new RightHandAiModel();
        model.setHeartRouteKey("right-hand.text.missing");
        when(heartRoutes.definitionsFresh("right-hand.text.missing")).thenReturn(List.of());

        ServiceException failure = assertThrows(ServiceException.class, () -> service.save(model, true));

        assertTrue(failure.getMessage().contains("未配置此路由的能力定义"));
    }

    @Test
    void saveRejectsCapabilityChangesOwnedByHeart() {
        RightHandAiModel model = new RightHandAiModel();
        model.setHeartRouteKey("right-hand.text.demo");
        ModelCapabilityDefinition current = new ModelCapabilityDefinition();
        current.setCode("text");
        when(heartRoutes.definitionsFresh("right-hand.text.demo")).thenReturn(List.of(current));
        ModelCapabilityDefinition changed = new ModelCapabilityDefinition();
        changed.setCode("changed");
        model.setCapabilities(List.of(changed));

        ServiceException failure = assertThrows(ServiceException.class, () -> service.save(model, true));

        assertTrue(failure.getMessage().contains("由 Heart 模型注册表维护"));
    }

    @Test
    void saveAcceptsAnUnchangedHeartSnapshot() {
        RightHandAiModel model = new RightHandAiModel();
        model.setHeartRouteKey("right-hand.text.demo");
        ModelCapabilityDefinition current = new ModelCapabilityDefinition();
        current.setCode("text");
        current.setBindings(List.of());
        model.setCapabilities(List.of(current));
        when(heartRoutes.definitionsFresh("right-hand.text.demo")).thenReturn(List.of(current));

        ServiceException failure = assertThrows(ServiceException.class, () -> service.save(model, true));

        assertTrue(failure.getMessage().contains("真实模型标识"));
    }
}
