package cn.tolim.righthand.core.config;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.tolim.righthand.core.web.resource.ProfileResourceAliasResolver;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

class ResourcesConfigProfileAliasTest {

    private static final String STORYBOARD_PATH = "/profile/aid/storyboard/img/2026/06/07/";

    @TempDir
    static Path profileRoot;

    private static AnnotationConfigWebApplicationContext context;
    private static MockMvc mockMvc;

    @Configuration
    @EnableWebMvc
    static class ProfileResourcesConfig implements WebMvcConfigurer {
        @Override
        public void addResourceHandlers(ResourceHandlerRegistry registry) {
            String location = "file:" + profileRoot.toAbsolutePath().toString().replace('\\', '/') + "/";
            ResourcesConfig.registerProfileResourceHandler(registry, location, new ProfileResourceAliasResolver(true));
        }
    }

    @BeforeAll
    static void setUp() throws Exception {
        Path storyboard = profileRoot.resolve("aid/storyboard/img/2026/06/07");
        Files.createDirectories(storyboard);
        Files.writeString(storyboard.resolve("1_03平角度 ： 眼平.jpg"), "alias-cover");
        Files.writeString(storyboard.resolve("7_04 茶色：怀旧.jpg"), "alias-cover-2");
        Files.writeString(storyboard.resolve("plain.jpg"), "plain-cover");
        Files.writeString(profileRoot.resolve("secret：x.jpg"), "secret-content");
        Files.writeString(profileRoot.getParent().resolve("secret：x.jpg"), "secret-content");
        context = new AnnotationConfigWebApplicationContext();
        context.register(ProfileResourcesConfig.class);
        context.setServletContext(new MockServletContext());
        context.refresh();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @AfterAll
    static void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void servesFullwidthAliasWhenOriginalColonPathDoesNotExist() throws Exception {
        String literalColon = STORYBOARD_PATH + "1_03%E5%B9%B3%E8%A7%92%E5%BA%A6%20:%20%E7%9C%BC%E5%B9%B3.jpg";
        String encodedColon = STORYBOARD_PATH + "1_03%E5%B9%B3%E8%A7%92%E5%BA%A6%20%3A%20%E7%9C%BC%E5%B9%B3.jpg";

        mockMvc.perform(get(URI.create(literalColon)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=2592000")))
                .andExpect(content().string("alias-cover"));
        mockMvc.perform(get(URI.create(encodedColon)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=2592000")))
                .andExpect(content().string("alias-cover"));
    }

    @Test
    void servesDirectFullwidthPathAndPlainPathWithoutAlias() throws Exception {
        mockMvc.perform(get(URI.create(
                        STORYBOARD_PATH + "1_03%E5%B9%B3%E8%A7%92%E5%BA%A6%20%EF%BC%9A%20%E7%9C%BC%E5%B9%B3.jpg")))
                .andExpect(status().isOk())
                .andExpect(content().string("alias-cover"));
        mockMvc.perform(get(URI.create(STORYBOARD_PATH + "plain.jpg")))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=2592000")))
                .andExpect(header().string("Cache-Control", containsString("public")))
                .andExpect(content().string("plain-cover"));
        mockMvc.perform(get(URI.create(STORYBOARD_PATH + "missing.jpg")))
                .andExpect(status().isNotFound())
                .andExpect(header().doesNotExist("Cache-Control"));
    }

    @Test
    void servesRangeResponsesWithCacheHeaders() throws Exception {
        mockMvc.perform(get(URI.create(STORYBOARD_PATH + "plain.jpg")).header("Range", "bytes=0-4"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string("Cache-Control", containsString("max-age=2592000")))
                .andExpect(header().string("Content-Range", "bytes 0-4/11"))
                .andExpect(content().string("plain"));
    }

    @Test
    void rejectsTraversalAttemptsThatWouldReachSiblingAliasFile() throws Exception {
        List<String> unsafePaths = List.of(
                "/profile/aid/../secret:x.jpg",
                "/profile/aid/%2e%2e/secret:x.jpg",
                "/profile/aid/%252e%252e/secret:x.jpg",
                "/profile/aid/..%5csecret:x.jpg",
                "/profile/aid/%2e%2e%5csecret:x.jpg",
                "/profile/aid%2f..%2fsecret:x.jpg",
                "/profile/../secret%EF%BC%9Ax.jpg",
                "/profile/%2e%2e/secret%EF%BC%9Ax.jpg",
                "/profile/aid/./secret:x.jpg");

        for (String unsafePath : unsafePaths) {
            mockMvc.perform(get(URI.create(unsafePath))).andExpect(status().isNotFound());
        }
    }
}
