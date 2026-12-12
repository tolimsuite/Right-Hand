package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.node.CanvasNodeTypeCatalog;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class CanvasNodeTypeControllerTest {

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CanvasNodeTypeController(new CanvasNodeTypeCatalog()))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void listReturnsTheWholeBuiltinCatalog() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvas-node-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeTypes.length()").value(13))
                .andExpect(jsonPath("$.nodeTypes[0].name").value("text"))
                .andExpect(jsonPath("$.nodeTypes[12].name").value("batch_table"));
    }

    @Test
    void listDescribesEachNodeTypeForTheClient() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvas-node-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeTypes[1].name").value("image"))
                .andExpect(jsonPath("$.nodeTypes[1].label").value("Image"))
                .andExpect(jsonPath("$.nodeTypes[1].category").value("media"))
                .andExpect(jsonPath("$.nodeTypes[1].mediaKind").value("image"))
                .andExpect(jsonPath("$.nodeTypes[1].resizable").value(true))
                .andExpect(jsonPath("$.nodeTypes[1].connectable").value(true))
                .andExpect(jsonPath("$.nodeTypes[1].defaultWidth").value(720.0))
                .andExpect(jsonPath("$.nodeTypes[1].defaultHeight").value(405.0))
                .andExpect(jsonPath("$.nodeTypes[3].name").value("script"))
                .andExpect(jsonPath("$.nodeTypes[3].connectable").value(false))
                .andExpect(jsonPath("$.nodeTypes[3].mediaKind").doesNotExist())
                .andExpect(jsonPath("$.nodeTypes[8].name").value("frame"))
                .andExpect(jsonPath("$.nodeTypes[8].category").value("structure"))
                .andExpect(jsonPath("$.nodeTypes[11].name").value("media_conversion"))
                .andExpect(jsonPath("$.nodeTypes[11].mediaKind").doesNotExist())
                .andExpect(jsonPath("$.nodeTypes[12].category").value("data"));
    }
}
