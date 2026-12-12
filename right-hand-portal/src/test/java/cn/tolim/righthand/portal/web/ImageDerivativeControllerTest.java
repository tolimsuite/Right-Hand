package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.plugin.image.ImageDerivativeService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class ImageDerivativeControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Pattern LOCATION_PATTERN = Pattern.compile("^/apis/right-hand.tolim.cn/v1/assets/([0-9a-f-]{36})/content$");

    static {
        System.setProperty("java.awt.headless", "true");
    }

    private final AssetRepository assets = mock(AssetRepository.class);
    private final ObjectStorage storage = mock(ObjectStorage.class);
    private final ImageDerivativeService imageDerivativeService = new ImageDerivativeService(assets, storage,
            Clock.fixed(NOW, ZoneOffset.UTC), 33_554_432L, 40_000_000L);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ImageDerivativeController(imageDerivativeService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void deriveReturns201WithTheDerivedMetadataAndItsContentLocation() throws Exception {
        MediaAsset source = storedImage("image/png", png(4, 4));

        MvcResult result = mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/image-derivatives", source.assetId().value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operations":[
                                  {"type":"crop","x":1,"y":1,"width":2,"height":2},
                                  {"type":"watermark","text":"AIGC","position":"bottom-right",
                                   "opacity":0.5,"margin":4}
                                ]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mediaType").value("image/png"))
                .andExpect(jsonPath("$.width").value(2))
                .andExpect(jsonPath("$.height").value(2))
                .andExpect(jsonPath("$.uri").value("memory://assets/derived"))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        Matcher location = LOCATION_PATTERN.matcher(result.getResponse().getHeader(HttpHeaders.LOCATION));
        assertTrue(location.matches());
        assertEquals(location.group(1), JsonPath.read(body, "$.assetId"));
        assertEquals(64, ((String) JsonPath.read(body, "$.sha256")).length());
        assertTrue(((Integer) JsonPath.read(body, "$.sizeBytes")) > 0);
        verify(assets).save(any(MediaAsset.class));
    }

    @Test
    void deriveReencodesToJpegOnRequest() throws Exception {
        MediaAsset source = storedImage("image/png", png(2, 2));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/image-derivatives", source.assetId().value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"operations\":[{\"type\":\"format\",\"format\":\"jpeg\"}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mediaType").value("image/jpeg"))
                .andExpect(jsonPath("$.uri").value("memory://assets/derived"));
    }

    @Test
    void deriveRejectsAnUnknownSourceAsset() throws Exception {
        when(assets.findById(any(Id.class))).thenReturn(Optional.empty());

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/image-derivatives", Id.generate().value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"operations\":[{\"type\":\"rotate\",\"degrees\":90}]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void deriveRejectsANonImageSource() throws Exception {
        MediaAsset source = storedImage("video/mp4", png(2, 2));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/image-derivatives", source.assetId().value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"operations\":[{\"type\":\"rotate\",\"degrees\":90}]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PLUGIN_4016"));
    }

    @Test
    void deriveRejectsACropOutsideTheSource() throws Exception {
        MediaAsset source = storedImage("image/png", png(2, 2));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/image-derivatives", source.assetId().value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"operations\":[{\"type\":\"crop\",\"x\":1,\"y\":1,\"width\":2,\"height\":2}]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PLUGIN_4018"));
    }

    @Test
    void deriveRejectsAnOpacityOutsideTheUnitInterval() throws Exception {
        MediaAsset source = storedImage("image/png", png(2, 2));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/image-derivatives", source.assetId().value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"operations":[{"type":"watermark","text":"AIGC","position":"center",
                                 "opacity":1.5,"margin":4}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void deriveRejectsAnEmptyOperationList() throws Exception {
        MediaAsset source = storedImage("image/png", png(2, 2));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/image-derivatives", source.assetId().value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"operations\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void deriveRejectsAnUnknownOperationType() throws Exception {
        MediaAsset source = storedImage("image/png", png(2, 2));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/image-derivatives", source.assetId().value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"operations\":[{\"type\":\"blur\",\"radius\":2}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void deriveRejectsANonQuarterTurnRotation() throws Exception {
        MediaAsset source = storedImage("image/png", png(2, 2));

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/image-derivatives", source.assetId().value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"operations\":[{\"type\":\"rotate\",\"degrees\":45}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void deriveRejectsAnInvalidAssetId() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/assets/{assetId}/image-derivatives", "not-an-id")
                        .contentType(APPLICATION_JSON)
                        .content("{\"operations\":[{\"type\":\"rotate\",\"degrees\":90}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    private MediaAsset storedImage(String mediaType, byte[] content) {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null,
                "memory://assets/source/" + UUID.randomUUID(), mediaType, content.length, null, null, null, null,
                NOW);
        when(assets.findById(asset.assetId())).thenReturn(Optional.of(asset));
        when(storage.get(asset.uri())).thenReturn(Optional.of(content));
        when(storage.put(any(byte[].class), eq("image/png"))).thenReturn("memory://assets/derived");
        when(storage.put(any(byte[].class), eq("image/jpeg"))).thenReturn("memory://assets/derived");
        return asset;
    }

    private static byte[] png(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.BLACK);
            graphics.fillRect(0, 0, width, height);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", buffer);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return buffer.toByteArray();
    }
}
