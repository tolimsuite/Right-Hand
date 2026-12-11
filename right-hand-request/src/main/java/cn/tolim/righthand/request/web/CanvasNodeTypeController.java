package cn.tolim.righthand.request.web;

import cn.tolim.righthand.canvas.CanvasNodeTypeCatalog;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.request.api.CanvasNodeTypesView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CanvasNodeTypeController {

    private final CanvasNodeTypeCatalog catalog;

    public CanvasNodeTypeController(CanvasNodeTypeCatalog catalog) {
        this.catalog = Validate.notNull(catalog, "catalog");
    }

    @GetMapping(path = ApiRoutes.CANVAS_NODE_TYPES)
    public CanvasNodeTypesView list() {
        return CanvasNodeTypesView.of(catalog.nodeTypes());
    }
}
