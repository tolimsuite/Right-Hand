package cn.tolim.righthand.application.core.generation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.generation.service.GenerationResourceResolver.ResolvedResource;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.ReferenceAudioInput;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.support.exception.ServiceException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GenerationVideoReferencesTest {
    @Test
    void resolvesRelativeStoragePathsForFramesAndReferenceArrays() {
        OssProperties properties = new OssProperties();
        properties.setUploadMode("cos");
        properties.setResourceAccessDomain("https://cdn.example.test");
        properties.setLocalDomain("https://cdn.example.test");
        OssConfigManager ossConfigManager = mock(OssConfigManager.class);
        when(ossConfigManager.getOssProperties()).thenReturn(properties);
        MediaUrlResolver resolver = new MediaUrlResolver(ossConfigManager);
        List<ResolvedResource> resources = List.of(
                resource(21L, "first", "FIRST_FRAME", "IMAGE", "/profile/aid/first.png", "image/png", null, null),
                resource(22L, "last", "LAST_FRAME", "IMAGE", "/profile/aid/last.png", "image/png", null, null),
                resource(23L, "ref", "REFERENCE", "IMAGE", "/profile/aid/ref.png", "image/png", null, null),
                resource(24L, "clip", "REFERENCE", "VIDEO", "/profile/aid/clip.mp4", "video/mp4", null, null));
        MediaVideoGenerateRequest request = new MediaVideoGenerateRequest();
        request.setCapabilityCode("reference_to_video");
        Map<String, Object> options = new LinkedHashMap<>();

        GenerationVideoReferences.apply(request, resources, options, resolver);

        assertEquals("https://cdn.example.test/profile/aid/first.png", request.getImageUrl());
        assertEquals("https://cdn.example.test/profile/aid/last.png", options.get("lastFrameImageUrl"));
        assertEquals(List.of("https://cdn.example.test/profile/aid/ref.png"), options.get("referenceImages"));
        assertEquals(
                List.of(Map.of(
                        "img_id", "https://cdn.example.test/profile/aid/ref.png",
                        "ref_name", "ref")),
                options.get("image_references"));
        assertEquals(List.of("https://cdn.example.test/profile/aid/clip.mp4"), options.get("referenceVideos"));
        assertEquals(
                List.of(Map.of(
                        "video_url", "https://cdn.example.test/profile/aid/clip.mp4",
                        "ref_name", "clip")),
                options.get("video_references"));
    }

    @Test
    void buildsNamedVendorReferenceArraysAndKeepsAudioMetadata() {
        MediaUrlResolver resolver = mock(MediaUrlResolver.class);
        when(resolver.toFullUrl(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        List<ResolvedResource> resources = List.of(
                resource(11L, "hero", "IMAGE", "https://example.test/hero.png", "image/png", null, null),
                resource(12L, "motion", "VIDEO", "https://example.test/motion.mp4", "video/mp4", null, null),
                resource(
                        13L,
                        "voice",
                        "AUDIO",
                        "https://example.test/voice.wav",
                        "audio/wav",
                        32000L,
                        "{\"format\":\"wav\",\"durationSeconds\":3}"));
        MediaVideoGenerateRequest request = new MediaVideoGenerateRequest();
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("image_references", List.of(Map.of("img_id", "https://spoof.test/raw.png")));

        GenerationVideoReferences.apply(request, resources, options, resolver);

        assertEquals(
                List.of(Map.of("img_id", "https://example.test/hero.png", "ref_name", "hero")),
                options.get("image_references"));
        assertEquals(
                List.of(Map.of("video_url", "https://example.test/motion.mp4", "ref_name", "motion")),
                options.get("video_references"));
        assertEquals(
                List.of(Map.of("audio_url", "https://example.test/voice.wav", "ref_name", "voice")),
                options.get("audio_references"));
        assertFalse(options.get("image_references").toString().contains("spoof.test"));
        ReferenceAudioInput audio = request.getReferenceAudios().get(0);
        assertEquals("wav", audio.getFormat());
        assertEquals(3000, audio.getDurationMs());
        assertEquals(32000L, audio.getFileSize());
        assertEquals("https://example.test/voice.wav", audio.getSampleUrl());
    }

    @Test
    void resolvesStructuredSubjectAliasesToTrustedResourceUrls() {
        MediaUrlResolver resolver = mock(MediaUrlResolver.class);
        when(resolver.toFullUrl(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        List<ResolvedResource> resources = List.of(
                resource(11L, "dog", "IMAGE", "https://example.test/dog.png", "image/png", null, null),
                resource(12L, "motion", "VIDEO", "https://example.test/motion.mp4", "video/mp4", null, null));
        Map<String, Object> subject = new LinkedHashMap<>();
        subject.put("name", "dog");
        subject.put("images", List.of("@dog", "dog"));
        subject.put("videos", List.of("motion"));
        subject.put("voice_id", "voice-1");
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("subjects", List.of(subject));

        GenerationVideoReferences.apply(new MediaVideoGenerateRequest(), resources, options, resolver);

        assertEquals(
                List.of(Map.of(
                        "name",
                        "dog",
                        "images",
                        List.of("https://example.test/dog.png"),
                        "videos",
                        List.of("https://example.test/motion.mp4"),
                        "voice_id",
                        "voice-1")),
                options.get("subjects"));
        assertFalse(options.get("subjects").toString().contains("@dog"));
    }

    @Test
    void rejectsUnknownSubjectAliasAndIncompleteSubject() {
        MediaUrlResolver resolver = mock(MediaUrlResolver.class);
        when(resolver.toFullUrl(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        List<ResolvedResource> resources =
                List.of(resource(11L, "dog", "IMAGE", "https://example.test/dog.png", "image/png", null, null));
        Map<String, Object> unknown = new LinkedHashMap<>();
        unknown.put("name", "cat");
        unknown.put("images", List.of("missing_alias"));
        Map<String, Object> unknownOptions = new LinkedHashMap<>();
        unknownOptions.put("subjects", List.of(unknown));
        ServiceException error = assertThrows(
                ServiceException.class,
                () -> GenerationVideoReferences.apply(
                        new MediaVideoGenerateRequest(), resources, unknownOptions, resolver));
        assertTrue(error.getMessage().contains("missing_alias"));

        Map<String, Object> incompleteOptions = new LinkedHashMap<>();
        incompleteOptions.put("subjects", List.of(Map.of("name", "cat")));
        ServiceException incomplete = assertThrows(
                ServiceException.class,
                () -> GenerationVideoReferences.apply(
                        new MediaVideoGenerateRequest(), resources, incompleteOptions, resolver));
        assertTrue(incomplete.getMessage().contains("主体引用需要"));
    }

    private static ResolvedResource resource(
            Long id,
            String mention,
            String mediaType,
            String url,
            String mimeType,
            Long fileSize,
            String metadataJson) {
        return new ResolvedResource(id, mention, "REFERENCE", mediaType, url, fileSize, mimeType, metadataJson, null);
    }

    private static ResolvedResource resource(
            Long id,
            String mention,
            String role,
            String mediaType,
            String url,
            String mimeType,
            Long fileSize,
            String metadataJson) {
        return new ResolvedResource(id, mention, role, mediaType, url, fileSize, mimeType, metadataJson, null);
    }
}
