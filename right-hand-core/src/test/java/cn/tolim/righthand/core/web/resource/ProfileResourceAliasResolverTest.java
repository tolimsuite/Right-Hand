package cn.tolim.righthand.core.web.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.resource.ResourceResolverChain;
import org.springframework.web.util.UriUtils;

class ProfileResourceAliasResolverTest {

    private static final String ORIGINAL_COLON_PATH =
            "aid/storyboard/img/2026/06/07/1_03%E5%B9%B3%E8%A7%92%E5%BA%A6%20:%20%E7%9C%BC%E5%B9%B3.jpg";
    private static final String ALIAS_PATH =
            "aid/storyboard/img/2026/06/07/1_03%E5%B9%B3%E8%A7%92%E5%BA%A6%20%EF%BC%9A%20%E7%9C%BC%E5%B9%B3.jpg";

    @Test
    void resolvesFullwidthAliasAfterOriginalPathMisses() {
        StubChain chain = new StubChain(ALIAS_PATH);
        ProfileResourceAliasResolver resolver = new ProfileResourceAliasResolver(true);

        Resource resource =
                resolver.resolveResource(new MockHttpServletRequest(), ORIGINAL_COLON_PATH, List.of(), chain);

        assertSame(chain.resource, resource);
        assertEquals(List.of(ORIGINAL_COLON_PATH, ALIAS_PATH), chain.resolvedPaths);
    }

    @Test
    void resolvesFullwidthAliasForEncodedColon() {
        String encodedColonPath =
                "aid/storyboard/img/2026/06/07/1_03%E5%B9%B3%E8%A7%92%E5%BA%A6%20%3A%20%E7%9C%BC%E5%B9%B3.jpg";
        StubChain chain = new StubChain(ALIAS_PATH);
        ProfileResourceAliasResolver resolver = new ProfileResourceAliasResolver(true);

        Resource resource = resolver.resolveResource(new MockHttpServletRequest(), encodedColonPath, List.of(), chain);

        assertSame(chain.resource, resource);
        assertEquals(List.of(encodedColonPath, ALIAS_PATH), chain.resolvedPaths);
    }

    @Test
    void prefersExistingOriginalResourceAndNeverTriesAlias() {
        StubChain chain = new StubChain(ORIGINAL_COLON_PATH, ALIAS_PATH);
        ProfileResourceAliasResolver resolver = new ProfileResourceAliasResolver(true);

        Resource resource =
                resolver.resolveResource(new MockHttpServletRequest(), ORIGINAL_COLON_PATH, List.of(), chain);

        assertSame(chain.resource, resource);
        assertEquals(List.of(ORIGINAL_COLON_PATH), chain.resolvedPaths);
    }

    @Test
    void leavesNonColonPathUntouched() {
        String plainPath = "aid/storyboard/img/2026/06/07/2_05%E4%B8%89%E5%88%86%E6%B3%95.jpg";
        StubChain chain = new StubChain();
        ProfileResourceAliasResolver resolver = new ProfileResourceAliasResolver(true);

        assertNull(resolver.resolveResource(new MockHttpServletRequest(), plainPath, List.of(), chain));
        assertEquals(List.of(plainPath), chain.resolvedPaths);
    }

    @Test
    void doesNotTryAliasOnNonWindowsPlatform() {
        ProfileResourceAliasResolver resolver = new ProfileResourceAliasResolver(false);
        StubChain chain = new StubChain(ALIAS_PATH);

        assertNull(resolver.resolveResource(new MockHttpServletRequest(), ORIGINAL_COLON_PATH, List.of(), chain));
        assertEquals(List.of(ORIGINAL_COLON_PATH), chain.resolvedPaths);
        assertTrue(resolver.aliasPath(ORIGINAL_COLON_PATH).isEmpty());
    }

    @Test
    void mapsEveryColonInDecodedPathToFullwidthColon() {
        ProfileResourceAliasResolver resolver = new ProfileResourceAliasResolver(true);

        assertEquals(Optional.of("aid/a%EF%BC%9Ab.jpg"), resolver.aliasPath("aid/a:b.jpg"));
        assertEquals(Optional.of("aid/a%EF%BC%9Ab.jpg"), resolver.aliasPath("aid/a%3Ab.jpg"));
        assertEquals(Optional.of("aid/dir%EF%BC%9A/a%EF%BC%9Ab.jpg"), resolver.aliasPath("aid/dir%3A/a%3Ab.jpg"));
        assertTrue(resolver.aliasPath("aid/plain.jpg").isEmpty());
        assertTrue(resolver.aliasPath(null).isEmpty());
        assertTrue(resolver.aliasPath("").isEmpty());
    }

    @Test
    void mapsAllAffectedOfficialCoverPathsToTheirFullwidthFileNames() {
        ProfileResourceAliasResolver resolver = new ProfileResourceAliasResolver(true);
        List<String> originalPaths = List.of(
                "aid/storyboard/img/2026/06/07/1_03平角度 : 眼平.jpg",
                "aid/storyboard/img/2026/06/07/1_07主观视角 : 第一人称.jpg",
                "aid/storyboard/img/2026/06/07/1_08 荷兰角 : 斜角.jpg",
                "aid/storyboard/img/2026/06/07/2_02侧面 : 剪影.jpg",
                "aid/storyboard/img/2026/06/07/4_07逆光 : 轮廓光.jpg",
                "aid/storyboard/img/2026/06/07/中全景 : 膝上景.png",
                "aid/storyboard/img/2026/06/07/7_04 茶色:怀旧.jpg",
                "aid/storyboard/img/2026/06/07/9_07 拉焦:变焦.jpg");

        for (String originalPath : originalPaths) {
            String requestPath = UriUtils.encodePath(originalPath, StandardCharsets.UTF_8);
            String aliasPath = resolver.aliasPath(requestPath).orElseThrow();
            assertEquals(originalPath.replace(':', '：'), UriUtils.decode(aliasPath, StandardCharsets.UTF_8));
        }
    }

    @Test
    void rejectsTraversalAndMalformedEncodedInput() {
        ProfileResourceAliasResolver resolver = new ProfileResourceAliasResolver(true);
        List<String> unsafePaths = List.of(
                "aid/../secret:1.jpg",
                "aid/%2e%2e/secret:1.jpg",
                "aid/%252e%252e/secret:1.jpg",
                "aid/%25252e%25252e/secret:1.jpg",
                "aid/..\\secret:1.jpg",
                "aid/..%5csecret:1.jpg",
                "aid/%2e%2e%5csecret:1.jpg",
                "aid%2f..%2fsecret:1.jpg",
                "aid/..%252fsecret:1.jpg",
                "/etc/secret:1.jpg",
                "aid/./secret:1.jpg",
                "aid/secret:1.jpg%00.png",
                "aid/secret:1.jpg%zz");

        for (String unsafePath : unsafePaths) {
            assertTrue(resolver.aliasPath(unsafePath).isEmpty(), unsafePath);
        }
    }

    @Test
    void resolveUrlPathAlsoFallsBackToAlias() {
        StubChain chain = new StubChain(ALIAS_PATH);
        ProfileResourceAliasResolver resolver = new ProfileResourceAliasResolver(true);

        String urlPath = resolver.resolveUrlPath(ORIGINAL_COLON_PATH, List.of(), chain);

        assertEquals("/resolved/" + ALIAS_PATH, urlPath);
        assertEquals(List.of(ORIGINAL_COLON_PATH, ALIAS_PATH), chain.resolvedPaths);
    }

    private static final class StubChain implements ResourceResolverChain {
        private final Set<String> availablePaths;
        private final List<String> resolvedPaths = new ArrayList<>();
        private final Resource resource = new ByteArrayResource(new byte[] {1});

        private StubChain(String... availablePaths) {
            this.availablePaths = Set.of(availablePaths);
        }

        @Override
        public Resource resolveResource(
                HttpServletRequest request, String requestPath, List<? extends Resource> locations) {
            resolvedPaths.add(requestPath);
            return availablePaths.contains(requestPath) ? resource : null;
        }

        @Override
        public String resolveUrlPath(String resourcePath, List<? extends Resource> locations) {
            resolvedPaths.add(resourcePath);
            return availablePaths.contains(resourcePath) ? "/resolved/" + resourcePath : null;
        }
    }
}
