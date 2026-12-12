package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

public final class CanvasCodec {

    private static final TypeReference<List<CanvasNode>> NODE_LIST = new TypeReference<>() {
    };
    private static final TypeReference<List<CanvasEdge>> EDGE_LIST = new TypeReference<>() {
    };
    private static final TypeReference<Map<String, Object>> VIEWPORT = new TypeReference<>() {
    };
    private static final TypeReference<CanvasDocument> DOCUMENT = new TypeReference<>() {
    };

    private final ObjectMapper mapper;

    public CanvasCodec(ObjectMapper mapper) {
        this.mapper = Validate.notNull(mapper, "mapper");
    }

    public String nodesToJson(Canvas canvas) {
        return write(canvas.nodes());
    }

    public String edgesToJson(Canvas canvas) {
        return write(canvas.edges());
    }

    public List<CanvasNode> nodesFromJson(String json) {
        return read(json, NODE_LIST);
    }

    public List<CanvasEdge> edgesFromJson(String json) {
        return read(json, EDGE_LIST);
    }

    public String viewportToJson(Map<String, Object> viewport) {
        return write(viewport);
    }

    public Map<String, Object> viewportFromJson(String json) {
        return read(json, VIEWPORT);
    }

    public String documentToJson(CanvasDocument document) {
        return write(document);
    }

    public CanvasDocument documentFromJson(String json) {
        return read(json, DOCUMENT);
    }

    private String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private <T> T read(String json, TypeReference<T> type) {
        try {
            return mapper.readValue(Validate.notNull(json, "json"), type);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }
}
