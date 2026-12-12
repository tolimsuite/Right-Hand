package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.node.CanvasNodeTypeCatalog;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.request.dto.CanvasNodeTypesView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import cn.tolim.righthand.request.web.ApiRoutes;

@RestController
public class CanvasNodeTypeController {

    private final CanvasNodeTypeCatalog catalog;

    public CanvasNodeTypeController(CanvasNodeTypeCatalog catalog) {
        this.catalog = Validate.notNull(catalog, "catalog");
    }

    @Operation(summary = "查询画布节点类型目录")
    @GetMapping(path = ApiRoutes.CANVAS_NODE_TYPES)
    public CanvasNodeTypesView list() {
        return CanvasNodeTypesView.of(catalog.nodeTypes());
    }
}
